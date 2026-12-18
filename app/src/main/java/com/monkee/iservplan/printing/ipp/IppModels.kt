package com.monkee.iservplan.printing.ipp

/**
 * Pure Kotlin RFC 8010 / RFC 8011 IPP binary protocol constants and AST models.
 */
object IppConstants {
    const val VERSION_1_1_MAJOR: Byte = 1
    const val VERSION_1_1_MINOR: Byte = 1
    const val VERSION_2_0_MAJOR: Byte = 2
    const val VERSION_2_0_MINOR: Byte = 0

    // Operations (RFC 8011 §4.4)
    const val OP_GET_PRINTER_ATTRIBUTES: Short = 0x000B

    // Status codes (RFC 8011 §13.1)
    const val STATUS_OK: Short = 0x0000
    const val STATUS_OK_IGNORED_OR_SUBSTITUTED: Short = 0x0001
    const val STATUS_CLIENT_ERROR_BAD_REQUEST: Short = 0x0400

    // Delimiter tags (RFC 8010 §3.5.1)
    const val TAG_OPERATION_ATTRIBUTES: Int = 0x01
    const val TAG_JOB_ATTRIBUTES: Int = 0x02
    const val TAG_END_OF_ATTRIBUTES: Int = 0x03
    const val TAG_PRINTER_ATTRIBUTES: Int = 0x04
    const val TAG_UNSUPPORTED_ATTRIBUTES: Int = 0x05

    // Out-of-band value tags (RFC 8010 §3.5.2)
    const val TAG_UNSUPPORTED: Int = 0x10
    const val TAG_UNKNOWN: Int = 0x12
    const val TAG_NO_VALUE: Int = 0x13
    const val TAG_NOT_SETTABLE: Int = 0x15
    const val TAG_DELETE_ATTRIBUTE: Int = 0x16
    const val TAG_ADMIN_DEFINE: Int = 0x17

    // Integer value tags
    const val TAG_INTEGER: Int = 0x21
    const val TAG_BOOLEAN: Int = 0x22
    const val TAG_ENUM: Int = 0x23

    // Octet-string value tags
    const val TAG_OCTET_STRING: Int = 0x30
    const val TAG_DATE_TIME: Int = 0x31
    const val TAG_RESOLUTION: Int = 0x32
    const val TAG_RANGE_OF_INTEGER: Int = 0x33
    const val TAG_BEG_COLLECTION: Int = 0x34
    const val TAG_TEXT_WITH_LANGUAGE: Int = 0x35
    const val TAG_NAME_WITH_LANGUAGE: Int = 0x36
    const val TAG_END_COLLECTION: Int = 0x37

    // Character-string value tags
    const val TAG_TEXT_WITHOUT_LANGUAGE: Int = 0x41
    const val TAG_NAME_WITHOUT_LANGUAGE: Int = 0x42
    const val TAG_KEYWORD: Int = 0x44
    const val TAG_URI: Int = 0x45
    const val TAG_URI_SCHEME: Int = 0x46
    const val TAG_CHARSET: Int = 0x47
    const val TAG_NATURAL_LANGUAGE: Int = 0x48
    const val TAG_MIME_MEDIA_TYPE: Int = 0x49
    const val TAG_MEMBER_ATTR_NAME: Int = 0x4A

    val DEFAULT_REQUESTED_ATTRIBUTES: List<String> = listOf(
        "printer-make-and-model",
        "printer-state",
        "printer-is-accepting-jobs",
        "uri-security-supported",
        "document-format-supported",
        "media-supported",
        "media-type-supported",
        "media-source-supported",
        "media-col-database",
        "sides-supported",
        "print-color-mode-supported",
        "output-bin-supported",
        "finishings-supported",
        "finishings-col-database",
        "copies-supported",
        "orientation-requested-supported",
        "print-quality-supported",
        "printer-resolution-supported"
    )
}

sealed class IppValue {
    abstract val tag: Int

    data class TextValue(override val tag: Int, val text: String) : IppValue()
    data class IntValue(val value: Int) : IppValue() {
        override val tag: Int = IppConstants.TAG_INTEGER
    }
    data class BoolValue(val value: Boolean) : IppValue() {
        override val tag: Int = IppConstants.TAG_BOOLEAN
    }
    data class EnumValue(val value: Int) : IppValue() {
        override val tag: Int = IppConstants.TAG_ENUM
    }
    data class RangeValue(val lower: Int, val upper: Int) : IppValue() {
        override val tag: Int = IppConstants.TAG_RANGE_OF_INTEGER
    }
    data class ResolutionValue(
        val crossFeed: Int,
        val feed: Int,
        val unit: Byte
    ) : IppValue() {
        override val tag: Int = IppConstants.TAG_RESOLUTION
    }
    data class OctetValue(override val tag: Int, val bytes: ByteArray) : IppValue() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is OctetValue) return false
            return tag == other.tag && bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = 31 * tag + bytes.contentHashCode()
    }
    data class OutOfBandValue(override val tag: Int) : IppValue()
    data class CollectionValue(val members: List<IppAttribute>) : IppValue() {
        override val tag: Int = IppConstants.TAG_BEG_COLLECTION
    }
    data class UnknownTagValue(override val tag: Int, val size: Int) : IppValue()
}

data class IppAttribute(
    val name: String,
    val values: List<IppValue>
)

data class IppAttributeGroup(
    val delimiterTag: Int,
    val attributes: List<IppAttribute>
)

data class IppRequest(
    val majorVersion: Byte = IppConstants.VERSION_2_0_MAJOR,
    val minorVersion: Byte = IppConstants.VERSION_2_0_MINOR,
    val operationId: Short,
    val requestId: Int,
    val groups: List<IppAttributeGroup>
)

data class IppResponse(
    val majorVersion: Byte,
    val minorVersion: Byte,
    val statusCode: Short,
    val requestId: Int,
    val groups: List<IppAttributeGroup>
) {
    fun findAttributes(name: String): List<IppValue> =
        groups.asSequence()
            .flatMap { it.attributes.asSequence() }
            .filter { it.name.equals(name, ignoreCase = true) }
            .flatMap { it.values.asSequence() }
            .toList()
}

data class IppDecodeLimits(
    val maxMessageBytes: Int = 2 * 1024 * 1024,
    val maxAttributeCount: Int = 4096,
    val maxValuesPerAttribute: Int = 1024,
    val maxNameLength: Int = 1024,
    val maxValueLength: Int = 32 * 1024,
    val maxCollectionDepth: Int = 16
)

sealed class IppDecodeResult {
    data class Success(val response: IppResponse) : IppDecodeResult()
    data class Error(val reason: String) : IppDecodeResult()
}
