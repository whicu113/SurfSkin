package com.monkee.iservplan.cases

enum class ItemTradeability {
    TRADEABLE,
    DEBUG_ONLY,
    ALL_RESERVED,
    NOT_OWNED
}

data class ItemTradeAvailability(
    val totalCount: Int,
    val tradeableCount: Int,
    val debugCount: Int,
    val reservedCount: Int,
    val status: ItemTradeability,
    val disabledReason: String?
)

data class TradeableItemGroup(
    val item: ItemDef,
    val availableInstanceIds: List<String>
) {
    val count: Int get() = availableInstanceIds.size
}

sealed class TradeScreenRoute {
    object Hub : TradeScreenRoute()
    data class CreateOffer(
        val selectedInstanceIds: List<String> = emptyList(),
        val mode: TradeMode? = null,
        val wants: List<TradeWant> = emptyList()
    ) : TradeScreenRoute()
    data class ScanQr(val hint: String? = null) : TradeScreenRoute()
    data class IncomingOffer(
        val offer: TradeMessage,
        val selectedCounterIds: List<String> = emptyList()
    ) : TradeScreenRoute()
    data class IncomingQuickOffer(
        val offer: TradeMessage,
        val selectedInstanceIds: List<String> = emptyList(),
        val errorMessage: String? = null
    ) : TradeScreenRoute()
    data class ReviewCounter(val counter: TradeMessage) : TradeScreenRoute()
    data class ReviewAccept(val accept: TradeMessage) : TradeScreenRoute()
    data class ReviewReceipt(val receipt: TradeMessage) : TradeScreenRoute()
    data class ReviewQuickReceipt(val receipt: TradeMessage) : TradeScreenRoute()
    data class OutgoingQr(
        val title: String,
        val subtitle: String,
        val payload: String,
        val tradeId: String,
        val expiresAtEpochMs: Long?,
        val isCompletedReceipt: Boolean = false
    ) : TradeScreenRoute()
    data class TradeCompleted(
        val record: TradeHistoryRecord,
        val receiptPayload: String? = null
    ) : TradeScreenRoute()
    object TradeHistory : TradeScreenRoute()
    data class ExpiredTrade(val message: String) : TradeScreenRoute()
    data class InvalidTrade(val title: String, val message: String) : TradeScreenRoute()
}

/**
 * Pure-Kotlin helpers for Trade UI state, item tradeability, German error mapping,
 * QR/file payload routing, and the debug-only in-memory simulated partner.
 */
object TradeUiLogic {

    fun evaluateItemTradeAvailability(
        instances: List<ItemInstance>,
        itemId: String
    ): ItemTradeAvailability {
        val matching = instances.filter { it.itemId == itemId }
        if (matching.isEmpty()) {
            return ItemTradeAvailability(
                totalCount = 0,
                tradeableCount = 0,
                debugCount = 0,
                reservedCount = 0,
                status = ItemTradeability.NOT_OWNED,
                disabledReason = "Dieses Item befindet sich nicht in deinem Inventar."
            )
        }
        val debugCount = matching.count { it.source == ItemSource.DEBUG }
        val reservedCount = matching.count { it.reservedByTradeId != null }
        val tradeableCount = matching.count { it.reservedByTradeId == null }

        return when {
            tradeableCount > 0 -> ItemTradeAvailability(
                totalCount = matching.size,
                tradeableCount = tradeableCount,
                debugCount = debugCount,
                reservedCount = reservedCount,
                status = ItemTradeability.TRADEABLE,
                disabledReason = null
            )
            else -> ItemTradeAvailability(
                totalCount = matching.size,
                tradeableCount = 0,
                debugCount = debugCount,
                reservedCount = reservedCount,
                status = ItemTradeability.ALL_RESERVED,
                disabledReason = "Alle Exemplare sind bereits in einem offenen Tausch gesperrt."
            )
        }
    }

    fun groupTradeableInventory(
        instances: List<ItemInstance>,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): List<TradeableItemGroup> {
        val catalogById = catalog.associateBy { it.id }
        return instances
            .asSequence()
            .filter { it.reservedByTradeId == null }
            .groupBy { it.itemId }
            .mapNotNull { (itemId, list) ->
                val def = catalogById[itemId] ?: return@mapNotNull null
                TradeableItemGroup(
                    item = def,
                    availableInstanceIds = list.map { it.instanceId }
                )
            }
            .sortedWith(
                compareByDescending<TradeableItemGroup> { it.item.rarity.ordinal }
                    .thenBy { it.item.weaponName.lowercase() }
                    .thenBy { it.item.skinName.lowercase() }
            )
    }

    fun addOneInstanceOfItem(
        selectedIds: List<String>,
        availableInstanceIds: List<String>,
        maxItems: Int = TradeProtocol.MAX_ITEMS_PER_SIDE
    ): List<String> {
        if (selectedIds.size >= maxItems) return selectedIds
        val nextId = availableInstanceIds.firstOrNull { it !in selectedIds } ?: return selectedIds
        return selectedIds + nextId
    }

    fun removeOneInstanceOfItem(
        selectedIds: List<String>,
        availableInstanceIds: List<String>
    ): List<String> {
        val idx = selectedIds.indexOfLast { it in availableInstanceIds }
        if (idx < 0) return selectedIds
        return selectedIds.toMutableList().apply { removeAt(idx) }
    }

    fun firstTradeableInstanceId(
        instances: List<ItemInstance>,
        itemId: String
    ): String? {
        return instances.firstOrNull {
            it.itemId == itemId && it.reservedByTradeId == null
        }?.instanceId
    }

    fun addWantItem(
        wants: List<TradeWant>,
        itemId: String,
        maxTotal: Int = TradeProtocol.MAX_ITEMS_PER_SIDE
    ): List<TradeWant> {
        val currentTotal = wants.sumOf { it.quantity }
        if (currentTotal >= maxTotal) return wants
        val existing = wants.indexOfFirst { it.itemId == itemId }
        return if (existing >= 0) {
            wants.toMutableList().apply {
                val prev = this[existing]
                this[existing] = prev.copy(quantity = prev.quantity + 1)
            }
        } else {
            if (wants.size >= maxTotal) return wants
            wants + TradeWant(itemId = itemId, quantity = 1)
        }
    }

    fun removeWantItem(
        wants: List<TradeWant>,
        itemId: String
    ): List<TradeWant> {
        val existing = wants.indexOfFirst { it.itemId == itemId }
        if (existing < 0) return wants
        val prev = wants[existing]
        return if (prev.quantity <= 1) {
            wants.toMutableList().apply { removeAt(existing) }
        } else {
            wants.toMutableList().apply {
                this[existing] = prev.copy(quantity = prev.quantity - 1)
            }
        }
    }

    fun decodeErrorMessage(error: TradeDecodeError): String = when (error) {
        TradeDecodeError.TOO_LARGE ->
            "Das Trade-Paket ist zu groß. Bitte nutze die Datei- oder Text-Alternative."
        TradeDecodeError.UNSUPPORTED_VERSION ->
            "Nicht unterstützte Protokoll-Version. Bitte prüft, ob beide Apps aktuell sind."
        TradeDecodeError.CHECKSUM_MISMATCH ->
            "Prüfsumme stimmt nicht – die Daten wurden unvollständig oder verändert übertragen."
        TradeDecodeError.EXPIRED ->
            "Dieses Trade-Angebot ist abgelaufen (Standard-Gültigkeit: 15 Minuten)."
        TradeDecodeError.UNKNOWN_TYPE ->
            "Unbekannter Trade-Nachrichtentyp."
        TradeDecodeError.UNKNOWN_ITEM ->
            "Das Angebot enthält ein unbekanntes Item (App-Version veraltet?)."
        TradeDecodeError.DUPLICATE_INSTANCE_ID ->
            "Das Paket enthält doppelte Item-Instanz-IDs und wurde abgelehnt."
        TradeDecodeError.INVALID_FIELDS ->
            "Ungültiges oder beschädigtes Trade-Paket."
    }

    fun tradeErrorMessage(error: TradeError): String = when (error) {
        TradeError.EMPTY_SELECTION -> "Bitte wähle mindestens 1 Item aus."
        TradeError.TOO_MANY_ITEMS ->
            "Maximal ${TradeProtocol.MAX_ITEMS_PER_SIDE} Items pro Seite erlaubt."
        TradeError.DUPLICATE_INSTANCE_ID ->
            "Mindestens eine Item-Instanz ist doppelt oder existiert bereits lokal."
        TradeError.ITEM_NOT_FOUND ->
            "Ein benötigtes Item ist nicht mehr im Inventar vorhanden."
        TradeError.DEBUG_ITEM_NOT_TRADEABLE ->
            "Debug-Items sind nicht handelbar."
        TradeError.ITEM_ALREADY_RESERVED ->
            "Ein ausgewähltes Item ist bereits in einem anderen offenen Tausch gesperrt."
        TradeError.UNKNOWN_ITEM ->
            "Ein Item aus dem Trade ist im lokalen Katalog unbekannt."
        TradeError.ALREADY_PROCESSED ->
            "Dieser Tausch wurde bereits abgeschlossen (Replay-Schutz)."
        TradeError.TRADE_ALREADY_OPEN ->
            "Für diese Trade-ID existiert bereits ein offener Vorgang."
        TradeError.TRADE_NOT_FOUND ->
            "Kein passender offener Tausch auf diesem Gerät gefunden."
        TradeError.INVALID_STATE ->
            "Die Nachricht passt nicht zum aktuellen Zustand dieses Tauschs."
        TradeError.EXPIRED ->
            "Dieser Tausch ist abgelaufen."
        TradeError.HASH_MISMATCH ->
            "Der Hash-Verweis passt nicht zur vorherigen Nachricht."
        TradeError.ITEM_MISMATCH ->
            "Die Items in der Nachricht stimmen nicht mit dem offenen Tausch überein."
        TradeError.SELF_TRADE_NOT_ALLOWED ->
            "Eigene Trade-Nachrichten können nicht auf demselben Gerät angenommen werden."
        TradeError.RESERVATION_MISSING ->
            "Die lokale Reservierung für diesen Tausch fehlt."
    }

    fun openTradeStatusLabel(status: OpenTradeStatus): String = when (status) {
        OpenTradeStatus.OFFER_SENT -> "Angebot gesendet · Warte auf Gegenangebot"
        OpenTradeStatus.COUNTER_SENT -> "Gegenangebot gesendet · Warte auf Bestätigung"
        OpenTradeStatus.ACCEPT_SENT -> "Bestätigung gesendet · Warte auf Quittung"
    }

    fun routeDecodedPayload(
        data: PlayerData,
        rawPayload: String,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeScreenRoute {
        val decoded = TradeProtocol.decode(rawPayload.trim(), nowEpochMs, catalog)
        if (decoded is TradeDecodeResult.Error) {
            return if (decoded.error == TradeDecodeError.EXPIRED) {
                TradeScreenRoute.ExpiredTrade(decodeErrorMessage(decoded.error))
            } else {
                TradeScreenRoute.InvalidTrade(
                    title = "Ungültiger Trade",
                    message = decodeErrorMessage(decoded.error)
                )
            }
        }
        val msg = (decoded as TradeDecodeResult.Success).message
        return routeDecodedMessage(data, msg, nowEpochMs, catalog)
    }

    fun routeDecodedMessage(
        data: PlayerData,
        msg: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeScreenRoute {
        if (nowEpochMs >= msg.expiresAtEpochMs) {
            return TradeScreenRoute.ExpiredTrade("Dieses Trade-Angebot ist abgelaufen.")
        }
        if (msg.tradeId in data.processedTradeIds) {
            return TradeScreenRoute.InvalidTrade(
                title = "Bereits verarbeitet",
                message = tradeErrorMessage(TradeError.ALREADY_PROCESSED)
            )
        }
        if (msg.senderId == data.playerId) {
            return TradeScreenRoute.InvalidTrade(
                title = "Ungültiger Trade",
                message = tradeErrorMessage(TradeError.SELF_TRADE_NOT_ALLOWED)
            )
        }

        return when (msg.type) {
            TradeMessageType.OFFER -> {
                val err = TradeEngine.validateIncomingOffer(data, msg, nowEpochMs, catalog)
                if (err != null) {
                    if (err.error == TradeError.EXPIRED) {
                        TradeScreenRoute.ExpiredTrade(tradeErrorMessage(err.error))
                    } else {
                        TradeScreenRoute.InvalidTrade("Ungültiges Angebot", tradeErrorMessage(err.error))
                    }
                } else if (msg.mode == TradeMode.QUICK) {
                    when (val fulfillment = TradeEngine.resolveQuickFulfillment(data, msg.wants, catalog = catalog)) {
                        is TradeResult.Success -> TradeScreenRoute.IncomingQuickOffer(
                            offer = msg,
                            selectedInstanceIds = fulfillment.value.map { it.instanceId },
                            errorMessage = null
                        )
                        is TradeResult.Error -> TradeScreenRoute.IncomingQuickOffer(
                            offer = msg,
                            selectedInstanceIds = emptyList(),
                            errorMessage = fulfillment.message
                        )
                    }
                } else {
                    TradeScreenRoute.IncomingOffer(offer = msg, selectedCounterIds = emptyList())
                }
            }

            TradeMessageType.COUNTER -> {
                if (msg.mode != TradeMode.SECURE) {
                    return TradeScreenRoute.InvalidTrade("Ungültiger Schritt", "Gegenangebot ist im Schnelltausch nicht vorgesehen.")
                }
                val open = data.openTrades.firstOrNull { it.tradeId == msg.tradeId }
                    ?: return TradeScreenRoute.InvalidTrade("Ungültiges Gegenangebot", tradeErrorMessage(TradeError.TRADE_NOT_FOUND))
                if (open.role != TradeRole.INITIATOR || open.status != OpenTradeStatus.OFFER_SENT || open.mode != TradeMode.SECURE) {
                    return TradeScreenRoute.InvalidTrade("Ungültiges Gegenangebot", tradeErrorMessage(TradeError.INVALID_STATE))
                }
                if (nowEpochMs >= open.expiresAtEpochMs) {
                    return TradeScreenRoute.ExpiredTrade(tradeErrorMessage(TradeError.EXPIRED))
                }
                if (msg.prevHash != open.lastMessageHash) {
                    return TradeScreenRoute.InvalidTrade("Ungültiges Gegenangebot", tradeErrorMessage(TradeError.HASH_MISMATCH))
                }
                if (msg.initiatorItems != open.initiatorItems) {
                    return TradeScreenRoute.InvalidTrade("Ungültiges Gegenangebot", tradeErrorMessage(TradeError.ITEM_MISMATCH))
                }
                TradeScreenRoute.ReviewCounter(counter = msg)
            }

            TradeMessageType.ACCEPT -> {
                if (msg.mode != TradeMode.SECURE) {
                    return TradeScreenRoute.InvalidTrade("Ungültiger Schritt", "ACCEPT ist im Schnelltausch nicht vorgesehen.")
                }
                val open = data.openTrades.firstOrNull { it.tradeId == msg.tradeId }
                    ?: return TradeScreenRoute.InvalidTrade("Ungültige Bestätigung", tradeErrorMessage(TradeError.TRADE_NOT_FOUND))
                if (open.role != TradeRole.RESPONDER || open.status != OpenTradeStatus.COUNTER_SENT || open.mode != TradeMode.SECURE) {
                    return TradeScreenRoute.InvalidTrade("Ungültige Bestätigung", tradeErrorMessage(TradeError.INVALID_STATE))
                }
                if (nowEpochMs >= open.expiresAtEpochMs) {
                    return TradeScreenRoute.ExpiredTrade(tradeErrorMessage(TradeError.EXPIRED))
                }
                if (msg.prevHash != open.lastMessageHash) {
                    return TradeScreenRoute.InvalidTrade("Ungültige Bestätigung", tradeErrorMessage(TradeError.HASH_MISMATCH))
                }
                if (msg.initiatorItems != open.initiatorItems || msg.responderItems != open.responderItems) {
                    return TradeScreenRoute.InvalidTrade("Ungültige Bestätigung", tradeErrorMessage(TradeError.ITEM_MISMATCH))
                }
                TradeScreenRoute.ReviewAccept(accept = msg)
            }

            TradeMessageType.RECEIPT -> {
                val open = data.openTrades.firstOrNull { it.tradeId == msg.tradeId }
                    ?: return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.TRADE_NOT_FOUND))
                if (open.mode != msg.mode) {
                    return TradeScreenRoute.InvalidTrade("Ungültige Quittung", "Modus der Quittung passt nicht zum offenen Tausch.")
                }
                if (nowEpochMs >= open.expiresAtEpochMs) {
                    return TradeScreenRoute.ExpiredTrade(tradeErrorMessage(TradeError.EXPIRED))
                }
                if (msg.prevHash != open.lastMessageHash) {
                    return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.HASH_MISMATCH))
                }
                if (msg.mode == TradeMode.QUICK) {
                    if (open.role != TradeRole.INITIATOR || open.status != OpenTradeStatus.OFFER_SENT) {
                        return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.INVALID_STATE))
                    }
                    if (msg.initiatorItems != open.initiatorItems) {
                        return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.ITEM_MISMATCH))
                    }
                    val expectedCounts = open.wants.associate { it.itemId to it.quantity }
                    val actualCounts = msg.responderItems.groupingBy { it.itemId }.eachCount()
                    if (actualCounts != expectedCounts) {
                        return TradeScreenRoute.InvalidTrade(
                            "Abweichende Gegenleistung",
                            "Die gelieferten Items/Mengen in der Quittung entsprechen nicht deinen Wunsch-Items."
                        )
                    }
                    TradeScreenRoute.ReviewQuickReceipt(receipt = msg)
                } else {
                    if (open.role != TradeRole.INITIATOR || open.status != OpenTradeStatus.ACCEPT_SENT) {
                        return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.INVALID_STATE))
                    }
                    if (msg.initiatorItems != open.initiatorItems || msg.responderItems != open.responderItems) {
                        return TradeScreenRoute.InvalidTrade("Ungültige Quittung", tradeErrorMessage(TradeError.ITEM_MISMATCH))
                    }
                    TradeScreenRoute.ReviewReceipt(receipt = msg)
                }
            }
        }
    }
}

/**
 * Debug-only, strictly in-memory simulated second player so the full 5-step QR trade
 * can be exercised end-to-end on a single device without touching real inventory persistence.
 */
object SimulatedTradePartner {

    const val PARTNER_ID = "sim-partner-debug"

    fun createInitialData(nowEpochMs: Long): PlayerData = PlayerData(
        playerId = PARTNER_ID,
        instances = listOf(
            ItemInstance("sim-inst-1", "wk_crimson_20", nowEpochMs - 50_000L, ItemSource.DAILY_CASE),
            ItemInstance("sim-inst-2", "wk_cobalt_09", nowEpochMs - 40_000L, ItemSource.DAILY_CASE),
            ItemInstance("sim-inst-3", "st_aurora_15", nowEpochMs - 30_000L, ItemSource.DAILY_CASE),
            ItemInstance("sim-inst-4", "kn_glacier_23", nowEpochMs - 20_000L, ItemSource.DAILY_CASE)
        )
    )

    fun createOfferFromPartner(
        partnerData: PlayerData,
        nowEpochMs: Long
    ): TradeResult<Pair<TradeMessage, String>> {
        val candidate = partnerData.instances.firstOrNull {
            it.reservedByTradeId == null
        } ?: return TradeResult.Error(TradeError.ITEM_NOT_FOUND, "Simulierter Partner hat keine freien Items.")

        return when (val res = TradeEngine.createOffer(partnerData, listOf(candidate.instanceId), nowEpochMs)) {
            is TradeResult.Error -> res
            is TradeResult.Success -> TradeResult.Success(
                updatedData = res.updatedData,
                value = res.value to TradeProtocol.encode(res.value)
            )
        }
    }

    fun respondToIncomingPayload(
        partnerData: PlayerData,
        rawPayload: String,
        nowEpochMs: Long
    ): Result<Pair<PlayerData, String>> {
        val decoded = TradeProtocol.decode(rawPayload.trim(), nowEpochMs)
        if (decoded is TradeDecodeResult.Error) {
            return Result.failure(IllegalArgumentException(TradeUiLogic.decodeErrorMessage(decoded.error)))
        }
        val msg = (decoded as TradeDecodeResult.Success).message
        return when (msg.type) {
            TradeMessageType.OFFER -> {
                if (msg.mode == TradeMode.QUICK) {
                    when (val res = TradeEngine.acceptQuickOffer(partnerData, msg, nowEpochMs)) {
                        is TradeResult.Error -> Result.failure(IllegalStateException(res.message))
                        is TradeResult.Success -> Result.success(res.updatedData to TradeProtocol.encode(res.value))
                    }
                } else {
                    val candidate = partnerData.instances.firstOrNull {
                        it.reservedByTradeId == null
                    } ?: return Result.failure(IllegalStateException("Simulierter Partner hat keine freien Items."))
                    when (val res = TradeEngine.createCounterOffer(partnerData, msg, listOf(candidate.instanceId), nowEpochMs)) {
                        is TradeResult.Error -> Result.failure(IllegalStateException(TradeUiLogic.tradeErrorMessage(res.error)))
                        is TradeResult.Success -> Result.success(res.updatedData to TradeProtocol.encode(res.value))
                    }
                }
            }

            TradeMessageType.ACCEPT -> {
                when (val res = TradeEngine.finalizeAsResponder(partnerData, msg, nowEpochMs)) {
                    is TradeResult.Error -> Result.failure(IllegalStateException(TradeUiLogic.tradeErrorMessage(res.error)))
                    is TradeResult.Success -> Result.success(res.updatedData to TradeProtocol.encode(res.value))
                }
            }

            else -> Result.failure(
                IllegalArgumentException("Simulierter Partner erwartet OFFER oder ACCEPT (erhalten: ${msg.type}).")
            )
        }
    }
}
