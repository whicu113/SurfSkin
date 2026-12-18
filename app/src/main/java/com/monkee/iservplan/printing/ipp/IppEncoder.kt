package com.monkee.iservplan.printing.ipp

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin RFC 8010/8011 binary IPP encoder.
 */
object IppEncoder {

    fun encodeGetPrinterAttributes(
        printerUri: String,
        requestId: Int = 1,
        requestedAttributes: List<String> = IppConstants.DEFAULT_REQUESTED_ATTRIBUTES,
        majorVersion: Byte = IppConstants.VERSION_2_0_MAJOR,
        minorVersion: Byte = IppConstants.VERSION_2_0_MINOR
    ): ByteArray {
        val opAttributes = mutableListOf(
            IppAttribute(
                "attributes-charset",
                listOf(IppValue.TextValue(IppConstants.TAG_CHARSET, "utf-8"))
            ),
            IppAttribute(
                "attributes-natural-language",
                listOf(IppValue.TextValue(IppConstants.TAG_NATURAL_LANGUAGE, "de"))
            ),
            IppAttribute(
                "printer-uri",
                listOf(IppValue.TextValue(IppConstants.TAG_URI, printerUri))
            )
        )
        if (requestedAttributes.isNotEmpty()) {
            opAttributes.add(
                IppAttribute(
                    "requested-attributes",
                    requestedAttributes.map { IppValue.TextValue(IppConstants.TAG_KEYWORD, it) }
                )
            )
        }
        return encodeRequest(
            IppRequest(
                majorVersion = majorVersion,
                minorVersion = minorVersion,
                operationId = IppConstants.OP_GET_PRINTER_ATTRIBUTES,
                requestId = requestId,
                groups = listOf(
                    IppAttributeGroup(
                        delimiterTag = IppConstants.TAG_OPERATION_ATTRIBUTES,
                        attributes = opAttributes
                    )
                )
            )
        )
    }

    fun encodeRequest(request: IppRequest): ByteArray {
        val out = ByteArrayOutputStream(256)
        out.write(request.majorVersion.toInt() and 0xFF)
        out.write(request.minorVersion.toInt() and 0xFF)
        writeShort(out, request.operationId.toInt())
        writeInt(out, request.requestId)
        writeGroups(out, request.groups)
        out.write(IppConstants.TAG_END_OF_ATTRIBUTES)
        return out.toByteArray()
    }

    /**
     * Encodes an [IppResponse] (primarily used for RFC round-trip testing and synthetic fixtures).
     */
    fun encodeResponse(response: IppResponse): ByteArray {
        val out = ByteArrayOutputStream(512)
        out.write(response.majorVersion.toInt() and 0xFF)
        out.write(response.minorVersion.toInt() and 0xFF)
        writeShort(out, response.statusCode.toInt())
        writeInt(out, response.requestId)
        writeGroups(out, response.groups)
        out.write(IppConstants.TAG_END_OF_ATTRIBUTES)
        return out.toByteArray()
    }

    private fun writeGroups(out: ByteArrayOutputStream, groups: List<IppAttributeGroup>) {
        for (group in groups) {
            if (group.delimiterTag == IppConstants.TAG_END_OF_ATTRIBUTES) continue
            out.write(group.delimiterTag and 0xFF)
            for (attr in group.attributes) {
                if (attr.values.isEmpty()) continue
                attr.values.forEachIndexed { index, value ->
                    val attrName = if (index == 0) attr.name else ""
                    writeValueEntry(out, attrName, value)
                }
            }
        }
    }

    private fun writeValueEntry(out: ByteArrayOutputStream, name: String, value: IppValue) {
        when (value) {
            is IppValue.CollectionValue -> {
                out.write(IppConstants.TAG_BEG_COLLECTION)
                writeStringWithLength(out, name)
                writeShort(out, 0) // begCollection has 0-length value
                for (member in value.members) {
                    if (member.values.isEmpty()) continue
                    member.values.forEachIndexed { idx, memberVal ->
                        if (idx == 0) {
                            out.write(IppConstants.TAG_MEMBER_ATTR_NAME)
                            writeShort(out, 0)
                            writeStringWithLength(out, member.name)
                        }
                        writeValueEntry(out, "", memberVal)
                    }
                }
                out.write(IppConstants.TAG_END_COLLECTION)
                writeShort(out, 0)
                writeShort(out, 0)
            }
            is IppValue.TextValue -> {
                out.write(value.tag and 0xFF)
                writeStringWithLength(out, name)
                writeStringWithLength(out, value.text)
            }
            is IppValue.IntValue -> {
                out.write(IppConstants.TAG_INTEGER)
                writeStringWithLength(out, name)
                writeShort(out, 4)
                writeInt(out, value.value)
            }
            is IppValue.BoolValue -> {
                out.write(IppConstants.TAG_BOOLEAN)
                writeStringWithLength(out, name)
                writeShort(out, 1)
                out.write(if (value.value) 1 else 0)
            }
            is IppValue.EnumValue -> {
                out.write(IppConstants.TAG_ENUM)
                writeStringWithLength(out, name)
                writeShort(out, 4)
                writeInt(out, value.value)
            }
            is IppValue.RangeValue -> {
                out.write(IppConstants.TAG_RANGE_OF_INTEGER)
                writeStringWithLength(out, name)
                writeShort(out, 8)
                writeInt(out, value.lower)
                writeInt(out, value.upper)
            }
            is IppValue.ResolutionValue -> {
                out.write(IppConstants.TAG_RESOLUTION)
                writeStringWithLength(out, name)
                writeShort(out, 9)
                writeInt(out, value.crossFeed)
                writeInt(out, value.feed)
                out.write(value.unit.toInt() and 0xFF)
            }
            is IppValue.OctetValue -> {
                out.write(value.tag and 0xFF)
                writeStringWithLength(out, name)
                val bytes = value.bytes
                require(bytes.size <= 0xFFFF) { "IPP octet value exceeds 65535 bytes" }
                writeShort(out, bytes.size)
                out.write(bytes)
            }
            is IppValue.OutOfBandValue -> {
                out.write(value.tag and 0xFF)
                writeStringWithLength(out, name)
                writeShort(out, 0)
            }
            is IppValue.UnknownTagValue -> {
                out.write(value.tag and 0xFF)
                writeStringWithLength(out, name)
                writeShort(out, 0)
            }
        }
    }

    private fun writeStringWithLength(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= 0xFFFF) { "IPP string exceeds 65535 bytes" }
        writeShort(out, bytes.size)
        out.write(bytes)
    }

    private fun writeShort(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }
}
