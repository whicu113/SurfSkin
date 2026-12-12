package com.monkee.iservplan.cases

import java.util.UUID

enum class TradeError {
    EMPTY_SELECTION,
    TOO_MANY_ITEMS,
    DUPLICATE_INSTANCE_ID,
    ITEM_NOT_FOUND,
    DEBUG_ITEM_NOT_TRADEABLE,
    ITEM_ALREADY_RESERVED,
    UNKNOWN_ITEM,
    ALREADY_PROCESSED,
    TRADE_ALREADY_OPEN,
    TRADE_NOT_FOUND,
    INVALID_STATE,
    EXPIRED,
    HASH_MISMATCH,
    ITEM_MISMATCH,
    SELF_TRADE_NOT_ALLOWED,
    RESERVATION_MISSING
}

sealed class TradeResult<out T> {
    data class Success<T>(
        val updatedData: PlayerData,
        val value: T
    ) : TradeResult<T>()

    data class Error(
        val error: TradeError,
        val message: String
    ) : TradeResult<Nothing>()
}

/**
 * Pure-Kotlin local QR trade state machine (`OFFER` -> `COUNTER` -> `ACCEPT` -> `RECEIPT`).
 *
 * All timestamps must be injected via [nowEpochMs] (never calls `System.currentTimeMillis`).
 * Every mutating method returns a new [PlayerData] snapshot inside [TradeResult.Success] for the
 * caller to persist atomically.
 *
 * Honest protocol limitation:
 * This offline QR trade protocol is NOT atomic. In Step 4, the responder (B) applies the swap
 * locally and emits a `RECEIPT`. If that `RECEIPT` never reaches the initiator (A), B owns A's
 * items while A's items unlock again after expiry, resulting in duplicated items across devices.
 * This is fundamental to server-less offline trading.
 */
object TradeEngine {

    /**
     * Step 1 (Initiator A): Locks A's selected instances with [tradeId] and emits an `OFFER`.
     */
    fun createOffer(
        data: PlayerData,
        offeredInstanceIds: List<String>,
        nowEpochMs: Long,
        tradeId: String = UUID.randomUUID().toString(),
        expiryDurationMs: Long = TradeProtocol.DEFAULT_EXPIRY_MS,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (nowEpochMs <= 0L || expiryDurationMs <= 0L) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Ungültige Zeitparameter.")
        }
        val normalizedTradeId = tradeId.trim()
        if (normalizedTradeId.isEmpty()) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Leere tradeId.")
        }
        if (normalizedTradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Diese tradeId wurde bereits verarbeitet.")
        }
        if (data.openTrades.any { it.tradeId == normalizedTradeId }) {
            return TradeResult.Error(TradeError.TRADE_ALREADY_OPEN, "Trade ist bereits offen.")
        }

        val selectionResult = selectAndValidateOwnedItems(
            data = data,
            instanceIds = offeredInstanceIds,
            catalog = catalog
        )
        if (selectionResult is TradeResult.Error) return selectionResult
        val offeredRefs = (selectionResult as TradeResult.Success).value

        val expiresAt = nowEpochMs + expiryDurationMs
        val offerMessage = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.OFFER,
            tradeId = normalizedTradeId,
            senderId = data.playerId,
            initiatorItems = offeredRefs,
            responderItems = emptyList(),
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            prevHash = null
        )
        val offerHash = TradeProtocol.messageHash(offerMessage)
        val offerPayload = TradeProtocol.encode(offerMessage)

        val lockedIds = offeredRefs.map { it.instanceId }.toHashSet()
        val updatedInstances = data.instances.map { inst ->
            if (inst.instanceId in lockedIds) inst.copy(reservedByTradeId = normalizedTradeId) else inst
        }
        val openTrade = OpenTrade(
            tradeId = normalizedTradeId,
            role = TradeRole.INITIATOR,
            status = OpenTradeStatus.OFFER_SENT,
            partnerId = null,
            initiatorItems = offeredRefs,
            responderItems = emptyList(),
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            lastMessageHash = offerHash,
            lastOutgoingPayload = offerPayload
        )
        val updatedData = data.copy(
            instances = updatedInstances,
            openTrades = data.openTrades + openTrade
        )
        return TradeResult.Success(updatedData, offerMessage)
    }

    /**
     * Read-only validation of an incoming `OFFER` for Responder B before selecting counter items.
     */
    fun validateIncomingOffer(
        data: PlayerData,
        offer: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult.Error? {
        if (offer.type != TradeMessageType.OFFER) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein OFFER.")
        }
        if (nowEpochMs >= offer.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Das Angebot ist abgelaufen.")
        }
        if (offer.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Angebote können nicht gescannt werden.")
        }
        if (offer.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits abgeschlossen.")
        }
        if (data.openTrades.any { it.tradeId == offer.tradeId }) {
            return TradeResult.Error(TradeError.TRADE_ALREADY_OPEN, "Für diese tradeId existiert bereits ein offener Trade.")
        }
        val incomingCheck = validateIncomingItems(data, offer.initiatorItems, catalog)
        if (incomingCheck != null) return incomingCheck
        return null
    }

    /**
     * Step 2 (Responder B): Validates A's `OFFER`, locks B's counter items with `offer.tradeId`,
     * and emits a `COUNTER` referencing the `OFFER` hash.
     */
    fun createCounterOffer(
        data: PlayerData,
        offer: TradeMessage,
        counterInstanceIds: List<String>,
        nowEpochMs: Long,
        expiryDurationMs: Long = TradeProtocol.DEFAULT_EXPIRY_MS,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (nowEpochMs <= 0L || expiryDurationMs <= 0L) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Ungültige Zeitparameter.")
        }
        val offerCheck = validateIncomingOffer(data, offer, nowEpochMs, catalog)
        if (offerCheck != null) return offerCheck

        val selectionResult = selectAndValidateOwnedItems(
            data = data,
            instanceIds = counterInstanceIds,
            catalog = catalog
        )
        if (selectionResult is TradeResult.Error) return selectionResult
        val counterRefs = (selectionResult as TradeResult.Success).value

        val offerIds = offer.initiatorItems.map { it.instanceId }.toHashSet()
        if (counterRefs.any { it.instanceId in offerIds }) {
            return TradeResult.Error(
                TradeError.DUPLICATE_INSTANCE_ID,
                "Doppelte instanceId zwischen Angebot und Gegenangebot."
            )
        }

        val expiresAt = minOf(offer.expiresAtEpochMs, nowEpochMs + expiryDurationMs)
        val offerHash = TradeProtocol.messageHash(offer)
        val counterMessage = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.COUNTER,
            tradeId = offer.tradeId,
            senderId = data.playerId,
            initiatorItems = offer.initiatorItems,
            responderItems = counterRefs,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            prevHash = offerHash
        )
        val counterHash = TradeProtocol.messageHash(counterMessage)
        val counterPayload = TradeProtocol.encode(counterMessage)

        val lockedIds = counterRefs.map { it.instanceId }.toHashSet()
        val updatedInstances = data.instances.map { inst ->
            if (inst.instanceId in lockedIds) inst.copy(reservedByTradeId = offer.tradeId) else inst
        }
        val openTrade = OpenTrade(
            tradeId = offer.tradeId,
            role = TradeRole.RESPONDER,
            status = OpenTradeStatus.COUNTER_SENT,
            partnerId = offer.senderId,
            initiatorItems = offer.initiatorItems,
            responderItems = counterRefs,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            lastMessageHash = counterHash,
            lastOutgoingPayload = counterPayload
        )
        val updatedData = data.copy(
            instances = updatedInstances,
            openTrades = data.openTrades + openTrade
        )
        return TradeResult.Success(updatedData, counterMessage)
    }

    /**
     * Step 3 (Initiator A): Validates B's `COUNTER` (matching `OFFER` hash + A's reserved items still intact)
     * and emits `ACCEPT`. A's items stay reserved; nothing is deleted or granted yet.
     */
    fun acceptCounterOffer(
        data: PlayerData,
        counter: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (counter.type != TradeMessageType.COUNTER) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein COUNTER.")
        }
        if (counter.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits abgeschlossen.")
        }
        val openTrade = data.openTrades.firstOrNull { it.tradeId == counter.tradeId }
            ?: return TradeResult.Error(TradeError.TRADE_NOT_FOUND, "Kein passender offener Trade gefunden.")
        if (openTrade.role != TradeRole.INITIATOR || openTrade.status != OpenTradeStatus.OFFER_SENT) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Trade befindet sich nicht im Zustand OFFER_SENT.")
        }
        if (nowEpochMs >= openTrade.expiresAtEpochMs || nowEpochMs >= counter.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Der Trade ist abgelaufen.")
        }
        if (counter.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Nachricht kann nicht als COUNTER akzeptiert werden.")
        }
        if (counter.prevHash != openTrade.lastMessageHash) {
            return TradeResult.Error(TradeError.HASH_MISMATCH, "Hash-Verweis passt nicht zum eigenen OFFER.")
        }
        if (counter.initiatorItems != openTrade.initiatorItems) {
            return TradeResult.Error(TradeError.ITEM_MISMATCH, "Angebots-Items im COUNTER stimmen nicht überein.")
        }

        val ownCheck = verifyReservedItemsIntact(data, openTrade.tradeId, openTrade.initiatorItems)
        if (ownCheck != null) return ownCheck

        val incomingCheck = validateIncomingItems(data, counter.responderItems, catalog)
        if (incomingCheck != null) return incomingCheck

        val expiresAt = minOf(openTrade.expiresAtEpochMs, counter.expiresAtEpochMs)
        val counterHash = TradeProtocol.messageHash(counter)
        val acceptMessage = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.ACCEPT,
            tradeId = openTrade.tradeId,
            senderId = data.playerId,
            initiatorItems = openTrade.initiatorItems,
            responderItems = counter.responderItems,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            prevHash = counterHash
        )
        val acceptHash = TradeProtocol.messageHash(acceptMessage)
        val acceptPayload = TradeProtocol.encode(acceptMessage)

        val updatedOpenTrades = data.openTrades.map { trade ->
            if (trade.tradeId == openTrade.tradeId) {
                trade.copy(
                    status = OpenTradeStatus.ACCEPT_SENT,
                    partnerId = counter.senderId,
                    responderItems = counter.responderItems,
                    expiresAtEpochMs = expiresAt,
                    lastMessageHash = acceptHash,
                    lastOutgoingPayload = acceptPayload
                )
            } else {
                trade
            }
        }
        return TradeResult.Success(data.copy(openTrades = updatedOpenTrades), acceptMessage)
    }

    /**
     * Step 4 (Responder B): Validates A's `ACCEPT`, applies the swap IMMEDIATELY to B's local
     * [PlayerData] (keeping A's original `instanceId`s, rejecting duplicates), marks `tradeId`
     * processed, records history, and emits `RECEIPT`.
     */
    fun finalizeAsResponder(
        data: PlayerData,
        accept: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (accept.type != TradeMessageType.ACCEPT) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein ACCEPT.")
        }
        if (accept.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits verarbeitet.")
        }
        val openTrade = data.openTrades.firstOrNull { it.tradeId == accept.tradeId }
            ?: return TradeResult.Error(TradeError.TRADE_NOT_FOUND, "Kein passender offener Trade gefunden.")
        if (openTrade.role != TradeRole.RESPONDER || openTrade.status != OpenTradeStatus.COUNTER_SENT) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Trade befindet sich nicht im Zustand COUNTER_SENT.")
        }
        if (nowEpochMs >= openTrade.expiresAtEpochMs || nowEpochMs >= accept.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Der Trade ist abgelaufen.")
        }
        if (accept.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Nachricht kann nicht als ACCEPT angewendet werden.")
        }
        if (accept.prevHash != openTrade.lastMessageHash) {
            return TradeResult.Error(TradeError.HASH_MISMATCH, "Hash-Verweis passt nicht zum eigenen COUNTER.")
        }
        if (accept.initiatorItems != openTrade.initiatorItems || accept.responderItems != openTrade.responderItems) {
            return TradeResult.Error(TradeError.ITEM_MISMATCH, "Items im ACCEPT stimmen nicht überein.")
        }

        val ownCheck = verifyReservedItemsIntact(data, openTrade.tradeId, openTrade.responderItems)
        if (ownCheck != null) return ownCheck

        val incomingCheck = validateIncomingItems(data, accept.initiatorItems, catalog)
        if (incomingCheck != null) return incomingCheck

        val receipt = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.RECEIPT,
            tradeId = openTrade.tradeId,
            senderId = data.playerId,
            initiatorItems = accept.initiatorItems,
            responderItems = accept.responderItems,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = accept.expiresAtEpochMs,
            prevHash = TradeProtocol.messageHash(accept)
        )
        val receiptPayload = TradeProtocol.encode(receipt)

        val updatedData = applySwap(
            data = data,
            tradeId = openTrade.tradeId,
            partnerId = accept.senderId,
            role = TradeRole.RESPONDER,
            mode = TradeMode.SECURE,
            wants = emptyList(),
            givenItems = openTrade.responderItems,
            receivedItems = accept.initiatorItems,
            nowEpochMs = nowEpochMs,
            receiptPayload = receiptPayload
        )
        return TradeResult.Success(updatedData, receipt)
    }

    /**
     * Step 5 (Initiator A): Validates B's `RECEIPT`, applies the swap locally to A's [PlayerData]
     * (keeping B's original `instanceId`s, rejecting duplicates), marks `tradeId` processed,
     * and records [TradeHistoryRecord].
     */
    fun finalizeAsInitiator(
        data: PlayerData,
        receipt: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeHistoryRecord> {
        if (receipt.type != TradeMessageType.RECEIPT) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein RECEIPT.")
        }
        if (receipt.mode != TradeMode.SECURE) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein SECURE-RECEIPT.")
        }
        if (receipt.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits verarbeitet.")
        }
        val openTrade = data.openTrades.firstOrNull { it.tradeId == receipt.tradeId }
            ?: return TradeResult.Error(TradeError.TRADE_NOT_FOUND, "Kein passender offener Trade gefunden.")
        if (openTrade.role != TradeRole.INITIATOR || openTrade.status != OpenTradeStatus.ACCEPT_SENT || openTrade.mode != TradeMode.SECURE) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Trade befindet sich nicht im Zustand ACCEPT_SENT.")
        }
        if (nowEpochMs >= openTrade.expiresAtEpochMs || nowEpochMs >= receipt.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Der Trade ist abgelaufen.")
        }
        if (receipt.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Nachricht kann nicht als RECEIPT angewendet werden.")
        }
        if (receipt.prevHash != openTrade.lastMessageHash) {
            return TradeResult.Error(TradeError.HASH_MISMATCH, "Hash-Verweis passt nicht zum eigenen ACCEPT.")
        }
        if (receipt.initiatorItems != openTrade.initiatorItems || receipt.responderItems != openTrade.responderItems) {
            return TradeResult.Error(TradeError.ITEM_MISMATCH, "Items im RECEIPT stimmen nicht überein.")
        }

        val ownCheck = verifyReservedItemsIntact(data, openTrade.tradeId, openTrade.initiatorItems)
        if (ownCheck != null) return ownCheck

        val incomingCheck = validateIncomingItems(data, receipt.responderItems, catalog)
        if (incomingCheck != null) return incomingCheck

        val updatedData = applySwap(
            data = data,
            tradeId = openTrade.tradeId,
            partnerId = receipt.senderId,
            role = TradeRole.INITIATOR,
            mode = TradeMode.SECURE,
            wants = emptyList(),
            givenItems = openTrade.initiatorItems,
            receivedItems = receipt.responderItems,
            nowEpochMs = nowEpochMs
        )
        return TradeResult.Success(updatedData, updatedData.tradeHistory.last())
    }

    // -------------------------------------------------------------------------
    // QUICK MODE (2 Scans: OFFER -> RECEIPT)
    // -------------------------------------------------------------------------

    /**
     * Quick Step 1 (Initiator A): Locks A's [offeredInstanceIds] with [tradeId], specifies [wants],
     * and emits a `QUICK` `OFFER`.
     */
    fun createQuickOffer(
        data: PlayerData,
        offeredInstanceIds: List<String>,
        wants: List<TradeWant>,
        nowEpochMs: Long,
        tradeId: String = UUID.randomUUID().toString(),
        expiryDurationMs: Long = TradeProtocol.DEFAULT_EXPIRY_MS,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (nowEpochMs <= 0L || expiryDurationMs <= 0L) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Ungültige Zeitparameter.")
        }
        val normalizedTradeId = tradeId.trim()
        if (normalizedTradeId.isEmpty()) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Leere tradeId.")
        }
        if (normalizedTradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Diese tradeId wurde bereits verarbeitet.")
        }
        if (data.openTrades.any { it.tradeId == normalizedTradeId }) {
            return TradeResult.Error(TradeError.TRADE_ALREADY_OPEN, "Trade ist bereits offen.")
        }

        val wantsCheck = validateWants(wants, catalog)
        if (wantsCheck != null) return wantsCheck

        val selectionResult = selectAndValidateOwnedItems(
            data = data,
            instanceIds = offeredInstanceIds,
            catalog = catalog
        )
        if (selectionResult is TradeResult.Error) return selectionResult
        val offeredRefs = (selectionResult as TradeResult.Success).value

        val expiresAt = nowEpochMs + expiryDurationMs
        val offerMessage = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.OFFER,
            mode = TradeMode.QUICK,
            tradeId = normalizedTradeId,
            senderId = data.playerId,
            initiatorItems = offeredRefs,
            responderItems = emptyList(),
            wants = wants,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            prevHash = null
        )
        val offerHash = TradeProtocol.messageHash(offerMessage)
        val offerPayload = TradeProtocol.encode(offerMessage)

        val lockedIds = offeredRefs.map { it.instanceId }.toHashSet()
        val updatedInstances = data.instances.map { inst ->
            if (inst.instanceId in lockedIds) inst.copy(reservedByTradeId = normalizedTradeId) else inst
        }
        val openTrade = OpenTrade(
            tradeId = normalizedTradeId,
            role = TradeRole.INITIATOR,
            status = OpenTradeStatus.OFFER_SENT,
            mode = TradeMode.QUICK,
            partnerId = null,
            initiatorItems = offeredRefs,
            responderItems = emptyList(),
            wants = wants,
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = expiresAt,
            lastMessageHash = offerHash,
            lastOutgoingPayload = offerPayload
        )
        return TradeResult.Success(
            updatedData = data.copy(
                instances = updatedInstances,
                openTrades = data.openTrades + openTrade
            ),
            value = offerMessage
        )
    }

    /**
     * Resolves which local instances on Responder B fulfill [wants] for a `QUICK` trade.
     * Enforces unreserved and non-`ItemSource.DEBUG` instances, preferring [preferredInstanceIds]
     * and otherwise selecting the oldest eligible instances first.
     */
    fun resolveQuickFulfillment(
        data: PlayerData,
        wants: List<TradeWant>,
        preferredInstanceIds: List<String> = emptyList(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<List<TradeItemRef>> {
        val wantsCheck = validateWants(wants, catalog)
        if (wantsCheck != null) return wantsCheck

        val preferredSet = preferredInstanceIds.toHashSet()
        val chosen = ArrayList<TradeItemRef>()
        val chosenIds = HashSet<String>()

        for (want in wants) {
            val matching = data.instances.filter { it.itemId == want.itemId }
            val eligible = matching
                .filter { it.reservedByTradeId == null && it.source != ItemSource.DEBUG && it.instanceId !in chosenIds }
                .sortedWith(
                    compareByDescending<ItemInstance> { it.instanceId in preferredSet }
                        .thenBy { it.acquiredAtEpochMs }
                )

            if (eligible.size < want.quantity) {
                val itemName = catalog.firstOrNull { it.id == want.itemId }?.fullName ?: want.itemId
                val hasOnlyDebug = matching.isNotEmpty() && matching.all { it.source == ItemSource.DEBUG }
                val hasReserved = matching.any { it.reservedByTradeId != null && it.source != ItemSource.DEBUG }
                return when {
                    hasOnlyDebug -> TradeResult.Error(
                        TradeError.DEBUG_ITEM_NOT_TRADEABLE,
                        "Für „$itemName“ sind nur Debug-Items vorhanden (im Schnelltausch nicht handelbar)."
                    )
                    hasReserved -> TradeResult.Error(
                        TradeError.ITEM_ALREADY_RESERVED,
                        "Für „$itemName“ sind nicht genügend ungesperrte Exemplare frei."
                    )
                    else -> TradeResult.Error(
                        TradeError.ITEM_NOT_FOUND,
                        "Dir fehlt mindestens ein Exemplar von „$itemName“ (benötigt: ${want.quantity}×)."
                    )
                }
            }

            eligible.take(want.quantity).forEach { inst ->
                chosenIds.add(inst.instanceId)
                chosen.add(TradeItemRef(instanceId = inst.instanceId, itemId = inst.itemId))
            }
        }
        return TradeResult.Success(data, chosen)
    }

    /**
     * Quick Step 2 / Scan 1 (Responder B): Validates A's `QUICK` `OFFER`, resolves B's eligible
     * instances for `offer.wants`, applies the swap IMMEDIATELY on B, and emits `RECEIPT`.
     */
    fun acceptQuickOffer(
        data: PlayerData,
        offer: TradeMessage,
        nowEpochMs: Long,
        preferredInstanceIds: List<String> = emptyList(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeMessage> {
        if (offer.type != TradeMessageType.OFFER || offer.mode != TradeMode.QUICK) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde ein Schnelltausch-OFFER.")
        }
        if (nowEpochMs >= offer.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Das Angebot ist abgelaufen.")
        }
        if (offer.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Angebote können nicht angenommen werden.")
        }
        if (offer.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits abgeschlossen.")
        }
        if (data.openTrades.any { it.tradeId == offer.tradeId }) {
            return TradeResult.Error(TradeError.TRADE_ALREADY_OPEN, "Für diese tradeId existiert bereits ein offener Trade.")
        }

        val incomingCheck = validateIncomingItems(data, offer.initiatorItems, catalog)
        if (incomingCheck != null) return incomingCheck

        val fulfillment = resolveQuickFulfillment(data, offer.wants, preferredInstanceIds, catalog)
        if (fulfillment is TradeResult.Error) return fulfillment
        val fulfilledRefs = (fulfillment as TradeResult.Success).value

        val receipt = TradeMessage(
            version = TradeProtocol.PROTOCOL_VERSION,
            type = TradeMessageType.RECEIPT,
            mode = TradeMode.QUICK,
            tradeId = offer.tradeId,
            senderId = data.playerId,
            initiatorItems = offer.initiatorItems,
            responderItems = fulfilledRefs,
            wants = emptyList(),
            createdAtEpochMs = nowEpochMs,
            expiresAtEpochMs = offer.expiresAtEpochMs,
            prevHash = TradeProtocol.messageHash(offer)
        )
        val receiptPayload = TradeProtocol.encode(receipt)

        val updatedData = applySwap(
            data = data,
            tradeId = offer.tradeId,
            partnerId = offer.senderId,
            role = TradeRole.RESPONDER,
            mode = TradeMode.QUICK,
            wants = offer.wants,
            givenItems = fulfilledRefs,
            receivedItems = offer.initiatorItems,
            nowEpochMs = nowEpochMs,
            receiptPayload = receiptPayload
        )
        return TradeResult.Success(updatedData, receipt)
    }

    /**
     * Quick Step 3 / Scan 2 (Initiator A): Validates B's `QUICK` `RECEIPT` (`prevHash` matches A's
     * `OFFER`, delivered `responderItems` match A's `wants` in exact itemIds and quantities),
     * removes A's locked items, adds B's items with original `instanceId`s, and writes `tradeHistory`.
     */
    fun finalizeQuickAsInitiator(
        data: PlayerData,
        receipt: TradeMessage,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): TradeResult<TradeHistoryRecord> {
        if (receipt.type != TradeMessageType.RECEIPT || receipt.mode != TradeMode.QUICK) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Erwartet wurde eine Schnelltausch-Quittung (RECEIPT).")
        }
        if (receipt.tradeId in data.processedTradeIds) {
            return TradeResult.Error(TradeError.ALREADY_PROCESSED, "Dieser Trade wurde bereits verarbeitet.")
        }
        val openTrade = data.openTrades.firstOrNull { it.tradeId == receipt.tradeId }
            ?: return TradeResult.Error(TradeError.TRADE_NOT_FOUND, "Kein passender offener Schnelltausch gefunden.")
        if (openTrade.role != TradeRole.INITIATOR || openTrade.status != OpenTradeStatus.OFFER_SENT || openTrade.mode != TradeMode.QUICK) {
            return TradeResult.Error(TradeError.INVALID_STATE, "Trade befindet sich nicht im Zustand Schnelltausch-OFFER.")
        }
        if (nowEpochMs >= openTrade.expiresAtEpochMs || nowEpochMs >= receipt.expiresAtEpochMs) {
            return TradeResult.Error(TradeError.EXPIRED, "Der Trade ist abgelaufen.")
        }
        if (receipt.senderId == data.playerId) {
            return TradeResult.Error(TradeError.SELF_TRADE_NOT_ALLOWED, "Eigene Nachricht kann nicht als RECEIPT angewendet werden.")
        }
        if (receipt.prevHash != openTrade.lastMessageHash) {
            return TradeResult.Error(TradeError.HASH_MISMATCH, "Hash-Verweis passt nicht zum eigenen OFFER.")
        }
        if (receipt.initiatorItems != openTrade.initiatorItems) {
            return TradeResult.Error(TradeError.ITEM_MISMATCH, "Angebots-Items im RECEIPT stimmen nicht überein.")
        }

        val ownCheck = verifyReservedItemsIntact(data, openTrade.tradeId, openTrade.initiatorItems)
        if (ownCheck != null) return ownCheck

        val incomingCheck = validateIncomingItems(data, receipt.responderItems, catalog)
        if (incomingCheck != null) return incomingCheck

        val expectedCounts = openTrade.wants.associate { it.itemId to it.quantity }
        val actualCounts = receipt.responderItems.groupingBy { it.itemId }.eachCount()
        if (actualCounts != expectedCounts) {
            return TradeResult.Error(
                TradeError.ITEM_MISMATCH,
                "Die gelieferten Items/Mengen im RECEIPT entsprechen nicht den gewünschten Items."
            )
        }

        val updatedData = applySwap(
            data = data,
            tradeId = openTrade.tradeId,
            partnerId = receipt.senderId,
            role = TradeRole.INITIATOR,
            mode = TradeMode.QUICK,
            wants = openTrade.wants,
            givenItems = openTrade.initiatorItems,
            receivedItems = receipt.responderItems,
            nowEpochMs = nowEpochMs
        )
        return TradeResult.Success(updatedData, updatedData.tradeHistory.last())
    }

    /**
     * Cancels an open (not yet finalized) trade and releases its reserved item locks.
     */
    fun cancelTrade(data: PlayerData, tradeId: String): TradeResult<OpenTrade> {
        val openTrade = data.openTrades.firstOrNull { it.tradeId == tradeId }
            ?: return TradeResult.Error(TradeError.TRADE_NOT_FOUND, "Offener Trade nicht gefunden.")

        val updatedInstances = data.instances.map { inst ->
            if (inst.reservedByTradeId == tradeId) inst.copy(reservedByTradeId = null) else inst
        }
        val updatedOpenTrades = data.openTrades.filterNot { it.tradeId == tradeId }
        return TradeResult.Success(
            updatedData = data.copy(
                instances = updatedInstances,
                openTrades = updatedOpenTrades
            ),
            value = openTrade
        )
    }

    /**
     * Removes expired open trades and releases their reserved item locks (as well as any orphaned locks).
     */
    fun cleanupExpired(data: PlayerData, nowEpochMs: Long): PlayerData {
        val activeTrades = data.openTrades.filter { nowEpochMs < it.expiresAtEpochMs }
        val activeIds = activeTrades.map { it.tradeId }.toHashSet()
        var changed = activeTrades.size != data.openTrades.size

        val updatedInstances = data.instances.map { inst ->
            val reservedId = inst.reservedByTradeId
            if (reservedId != null && reservedId !in activeIds) {
                changed = true
                inst.copy(reservedByTradeId = null)
            } else {
                inst
            }
        }
        return if (!changed) {
            data
        } else {
            data.copy(
                instances = updatedInstances,
                openTrades = activeTrades
            )
        }
    }

    private fun selectAndValidateOwnedItems(
        data: PlayerData,
        instanceIds: List<String>,
        catalog: List<ItemDef>
    ): TradeResult<List<TradeItemRef>> {
        if (instanceIds.isEmpty()) {
            return TradeResult.Error(TradeError.EMPTY_SELECTION, "Mindestens 1 Item auswählen.")
        }
        if (instanceIds.size > TradeProtocol.MAX_ITEMS_PER_SIDE) {
            return TradeResult.Error(
                TradeError.TOO_MANY_ITEMS,
                "Maximal ${TradeProtocol.MAX_ITEMS_PER_SIDE} Items pro Seite erlaubt."
            )
        }
        val seen = HashSet<String>(instanceIds.size)
        for (id in instanceIds) {
            if (!seen.add(id)) {
                return TradeResult.Error(TradeError.DUPLICATE_INSTANCE_ID, "Doppelte instanceId ausgewählt: $id.")
            }
        }

        val instancesById = data.instances.associateBy { it.instanceId }
        val validItemIds = catalog.asSequence().map { it.id }.toHashSet()
        val refs = ArrayList<TradeItemRef>(instanceIds.size)
        for (id in instanceIds) {
            val inst = instancesById[id]
                ?: return TradeResult.Error(TradeError.ITEM_NOT_FOUND, "Item-Instanz nicht im Inventar: $id.")
            if (inst.reservedByTradeId != null) {
                return TradeResult.Error(
                    TradeError.ITEM_ALREADY_RESERVED,
                    "Item ist bereits in einem anderen Trade gesperrt."
                )
            }
            if (inst.itemId !in validItemIds) {
                return TradeResult.Error(TradeError.UNKNOWN_ITEM, "Unbekannte itemId: ${inst.itemId}.")
            }
            refs.add(TradeItemRef(instanceId = inst.instanceId, itemId = inst.itemId))
        }
        return TradeResult.Success(data, refs)
    }

    private fun verifyReservedItemsIntact(
        data: PlayerData,
        tradeId: String,
        expectedItems: List<TradeItemRef>
    ): TradeResult.Error? {
        val instancesById = data.instances.associateBy { it.instanceId }
        for (ref in expectedItems) {
            val inst = instancesById[ref.instanceId]
                ?: return TradeResult.Error(
                    TradeError.ITEM_NOT_FOUND,
                    "Reserviertes Item fehlt im Inventar: ${ref.instanceId}."
                )
            if (inst.itemId != ref.itemId) {
                return TradeResult.Error(TradeError.ITEM_MISMATCH, "Item-Definition stimmt nicht überein.")
            }
            if (inst.reservedByTradeId != tradeId) {
                return TradeResult.Error(
                    TradeError.RESERVATION_MISSING,
                    "Item-Sperre für Trade $tradeId fehlt."
                )
            }
        }
        return null
    }

    private fun validateIncomingItems(
        data: PlayerData,
        incoming: List<TradeItemRef>,
        catalog: List<ItemDef>
    ): TradeResult.Error? {
        if (incoming.isEmpty()) {
            return TradeResult.Error(TradeError.EMPTY_SELECTION, "Keine Items im Angebot.")
        }
        if (incoming.size > TradeProtocol.MAX_ITEMS_PER_SIDE) {
            return TradeResult.Error(
                TradeError.TOO_MANY_ITEMS,
                "Maximal ${TradeProtocol.MAX_ITEMS_PER_SIDE} Items pro Seite erlaubt."
            )
        }
        val validItemIds = catalog.asSequence().map { it.id }.toHashSet()
        val localIds = data.instances.asSequence().map { it.instanceId }.toHashSet()
        val seenIncoming = HashSet<String>(incoming.size)
        for (ref in incoming) {
            if (!seenIncoming.add(ref.instanceId)) {
                return TradeResult.Error(
                    TradeError.DUPLICATE_INSTANCE_ID,
                    "Doppelte instanceId im eingehenden Angebot: ${ref.instanceId}."
                )
            }
            if (ref.instanceId in localIds) {
                return TradeResult.Error(
                    TradeError.DUPLICATE_INSTANCE_ID,
                    "Item-Instanz ${ref.instanceId} existiert bereits lokal."
                )
            }
            if (ref.itemId !in validItemIds) {
                return TradeResult.Error(TradeError.UNKNOWN_ITEM, "Unbekannte itemId: ${ref.itemId}.")
            }
        }
        return null
    }

    private fun validateWants(
        wants: List<TradeWant>,
        catalog: List<ItemDef>
    ): TradeResult.Error? {
        if (wants.isEmpty()) {
            return TradeResult.Error(TradeError.EMPTY_SELECTION, "Bitte mindestens 1 Wunsch-Item auswählen.")
        }
        if (wants.size > TradeProtocol.MAX_ITEMS_PER_SIDE) {
            return TradeResult.Error(
                TradeError.TOO_MANY_ITEMS,
                "Maximal ${TradeProtocol.MAX_ITEMS_PER_SIDE} Wunsch-Einträge erlaubt."
            )
        }
        val totalQty = wants.sumOf { it.quantity }
        if (totalQty !in 1..TradeProtocol.MAX_ITEMS_PER_SIDE) {
            return TradeResult.Error(
                TradeError.TOO_MANY_ITEMS,
                "Maximal ${TradeProtocol.MAX_ITEMS_PER_SIDE} Wunsch-Items insgesamt erlaubt."
            )
        }
        val validItemIds = catalog.asSequence().map { it.id }.toHashSet()
        val seenIds = HashSet<String>(wants.size)
        for (want in wants) {
            if (want.quantity < 1) {
                return TradeResult.Error(TradeError.INVALID_STATE, "Ungültige Wunsch-Anzahl.")
            }
            if (!seenIds.add(want.itemId)) {
                return TradeResult.Error(TradeError.INVALID_STATE, "Doppeltes Wunsch-Item: ${want.itemId}.")
            }
            if (want.itemId !in validItemIds) {
                return TradeResult.Error(TradeError.UNKNOWN_ITEM, "Unbekannte itemId in Wunsch-Items: ${want.itemId}.")
            }
        }
        return null
    }

    private fun applySwap(
        data: PlayerData,
        tradeId: String,
        partnerId: String,
        role: TradeRole,
        mode: TradeMode,
        wants: List<TradeWant>,
        givenItems: List<TradeItemRef>,
        receivedItems: List<TradeItemRef>,
        nowEpochMs: Long,
        receiptPayload: String? = null
    ): PlayerData {
        val givenIds = givenItems.map { it.instanceId }.toHashSet()
        val remainingInstances = data.instances.filterNot { it.instanceId in givenIds }
        val receivedInstances = receivedItems.map { ref ->
            ItemInstance(
                instanceId = ref.instanceId,
                itemId = ref.itemId,
                acquiredAtEpochMs = nowEpochMs,
                source = ItemSource.TRADE,
                reservedByTradeId = null
            )
        }
        val nextPendingReveal = data.pendingReveal?.takeUnless { it in givenIds }
        val nextProcessed = PlayerDataSerializer.boundProcessedTradeIds(
            data.processedTradeIds + tradeId
        )
        val record = TradeHistoryRecord(
            tradeId = tradeId,
            partnerId = partnerId,
            role = role,
            mode = mode,
            givenItems = givenItems,
            receivedItems = receivedItems,
            wants = wants,
            completedAtEpochMs = nowEpochMs,
            receiptPayload = receiptPayload
        )
        return data.copy(
            instances = remainingInstances + receivedInstances,
            pendingReveal = nextPendingReveal,
            openTrades = data.openTrades.filterNot { it.tradeId == tradeId },
            processedTradeIds = nextProcessed,
            tradeHistory = data.tradeHistory + record
        )
    }
}
