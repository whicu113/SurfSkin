package com.monkee.iservplan.cases

enum class TradeMode {
    SECURE,
    QUICK
}

enum class TradeMessageType {
    OFFER,
    COUNTER,
    ACCEPT,
    RECEIPT
}

data class TradeItemRef(
    val instanceId: String,
    val itemId: String
)

data class TradeWant(
    val itemId: String,
    val quantity: Int = 1
)

data class TradeMessage(
    val version: Int = TradeProtocol.PROTOCOL_VERSION,
    val type: TradeMessageType,
    val mode: TradeMode = TradeMode.SECURE,
    val tradeId: String,
    val senderId: String,
    val initiatorItems: List<TradeItemRef>,
    val responderItems: List<TradeItemRef> = emptyList(),
    val wants: List<TradeWant> = emptyList(),
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val prevHash: String? = null
)

enum class TradeRole {
    INITIATOR,
    RESPONDER
}

enum class OpenTradeStatus {
    OFFER_SENT,
    COUNTER_SENT,
    ACCEPT_SENT
}

data class OpenTrade(
    val tradeId: String,
    val role: TradeRole,
    val status: OpenTradeStatus,
    val mode: TradeMode = TradeMode.SECURE,
    val partnerId: String? = null,
    val initiatorItems: List<TradeItemRef>,
    val responderItems: List<TradeItemRef> = emptyList(),
    val wants: List<TradeWant> = emptyList(),
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val lastMessageHash: String,
    val lastOutgoingPayload: String? = null
)

data class TradeHistoryRecord(
    val tradeId: String,
    val partnerId: String,
    val role: TradeRole,
    val mode: TradeMode = TradeMode.SECURE,
    val givenItems: List<TradeItemRef>,
    val receivedItems: List<TradeItemRef>,
    val wants: List<TradeWant> = emptyList(),
    val completedAtEpochMs: Long,
    val receiptPayload: String? = null
)
