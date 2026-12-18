package com.monkee.iservplan.printing.ipp

import java.nio.charset.StandardCharsets

/**
 * Robust pure Kotlin RFC 8010/8011 binary IPP decoder.
 * - Enforces strict bounds and memory/size limits ([IppDecodeLimits]).
 * - Skips unknown delimiter/value tags and unknown attributes without failing.
 * - Never throws uncaught exceptions on truncated or malformed payloads.
 */
class IppDecoder(
    private val limits: IppDecodeLimits = IppDecodeLimits()
) {
    fun decodeResponse(bytes: ByteArray): IppDecodeResult {
        if (bytes.size > limits.maxMessageBytes) {
            return IppDecodeResult.Error("IPP-Nachricht überschreitet Größenlimit (${bytes.size} Bytes)")
        }
        if (bytes.size < 8) {
            return IppDecodeResult.Error("IPP-Nachricht zu kurz (${bytes.size} Bytes)")
        }

        return try {
            val reader = ByteReader(bytes)
            val major = reader.readByte()
            val minor = reader.readByte()
            val statusCode = reader.readShort().toShort()
            val requestId = reader.readInt()

            val groups = mutableListOf<IppAttributeGroup>()
            var currentGroupTag: Int? = null
            var currentAttributes = mutableListOf<IppAttribute>()
            var totalAttributes = 0

            fun flushGroup() {
                val tag = currentGroupTag
                if (tag != null) {
                    groups.add(IppAttributeGroup(tag, currentAttributes.toList()))
                    currentAttributes = mutableListOf()
                }
            }

            while (reader.hasRemaining()) {
                val tag = reader.readUnsignedByte()
                if (tag == IppConstants.TAG_END_OF_ATTRIBUTES) {
                    flushGroup()
                    return IppDecodeResult.Success(
                        IppResponse(
                            majorVersion = major,
                            minorVersion = minor,
                            statusCode = statusCode,
                            requestId = requestId,
                            groups = groups
                        )
                    )
                }

                if (isDelimiterTag(tag)) {
                    flushGroup()
                    currentGroupTag = tag
                    continue
                }

                if (currentGroupTag == null) {
                    return IppDecodeResult.Error("Attribut-Tag vor Gruppentrennzeichen (0x${tag.toString(16)})")
                }

                val nameLength = reader.readUnsignedShort()
                if (nameLength > limits.maxNameLength) {
                    return IppDecodeResult.Error("Attributname überschreitet Limit ($nameLength Bytes)")
                }
                val name = if (nameLength > 0) reader.readUtf8(nameLength) else ""

                val valueLength = reader.readUnsignedShort()
                if (valueLength > limits.maxValueLength) {
                    return IppDecodeResult.Error("Attributwert überschreitet Limit ($valueLength Bytes)")
                }

                val value = decodeValue(reader, tag, valueLength, depth = 0)
                    ?: return IppDecodeResult.Error("Ungültige Collection-Struktur bei '$name'")

                if (name.isNotEmpty()) {
                    totalAttributes++
                    if (totalAttributes > limits.maxAttributeCount) {
                        return IppDecodeResult.Error("Maximale Attributanzahl (${limits.maxAttributeCount}) überschritten")
                    }
                    currentAttributes.add(IppAttribute(name, listOf(value)))
                } else {
                    val last = currentAttributes.lastOrNull()
                        ?: return IppDecodeResult.Error("Zusätzlicher Wert ohne vorherigen Attributnamen")
                    if (last.values.size >= limits.maxValuesPerAttribute) {
                        return IppDecodeResult.Error("Maximale Werteanzahl für '${last.name}' überschritten")
                    }
                    currentAttributes[currentAttributes.lastIndex] = last.copy(values = last.values + value)
                }
            }

            // Truncated before TAG_END_OF_ATTRIBUTES
            IppDecodeResult.Error("IPP-Nachricht abgeschnitten (fehlendes end-of-attributes-tag)")
        } catch (e: TruncatedPayloadException) {
            IppDecodeResult.Error("IPP-Nachricht abgeschnitten: ${e.message}")
        } catch (e: LimitExceededException) {
            IppDecodeResult.Error("IPP-Limit überschritten: ${e.message}")
        } catch (e: Exception) {
            IppDecodeResult.Error("IPP-Dekodierungsfehler: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun decodeValue(
        reader: ByteReader,
        tag: Int,
        valueLength: Int,
        depth: Int
    ): IppValue? {
        if (tag == IppConstants.TAG_BEG_COLLECTION) {
            if (depth >= limits.maxCollectionDepth) {
                throw LimitExceededException("Maximale Collection-Tiefe (${limits.maxCollectionDepth}) überschritten")
            }
            if (valueLength > 0) {
                reader.skip(valueLength)
            }
            return decodeCollection(reader, depth + 1)
        }

        return when (tag) {
            IppConstants.TAG_UNSUPPORTED,
            IppConstants.TAG_UNKNOWN,
            IppConstants.TAG_NO_VALUE,
            IppConstants.TAG_NOT_SETTABLE,
            IppConstants.TAG_DELETE_ATTRIBUTE,
            IppConstants.TAG_ADMIN_DEFINE -> {
                if (valueLength > 0) reader.skip(valueLength)
                IppValue.OutOfBandValue(tag)
            }

            IppConstants.TAG_INTEGER -> {
                if (valueLength != 4) {
                    val skipped = reader.readBytes(valueLength)
                    IppValue.OctetValue(tag, skipped)
                } else {
                    IppValue.IntValue(reader.readInt())
                }
            }

            IppConstants.TAG_BOOLEAN -> {
                if (valueLength != 1) {
                    val skipped = reader.readBytes(valueLength)
                    IppValue.OctetValue(tag, skipped)
                } else {
                    IppValue.BoolValue(reader.readUnsignedByte() != 0)
                }
            }

            IppConstants.TAG_ENUM -> {
                if (valueLength != 4) {
                    val skipped = reader.readBytes(valueLength)
                    IppValue.OctetValue(tag, skipped)
                } else {
                    IppValue.EnumValue(reader.readInt())
                }
            }

            IppConstants.TAG_RANGE_OF_INTEGER -> {
                if (valueLength != 8) {
                    val skipped = reader.readBytes(valueLength)
                    IppValue.OctetValue(tag, skipped)
                } else {
                    IppValue.RangeValue(reader.readInt(), reader.readInt())
                }
            }

            IppConstants.TAG_RESOLUTION -> {
                if (valueLength != 9) {
                    val skipped = reader.readBytes(valueLength)
                    IppValue.OctetValue(tag, skipped)
                } else {
                    IppValue.ResolutionValue(
                        crossFeed = reader.readInt(),
                        feed = reader.readInt(),
                        unit = reader.readByte()
                    )
                }
            }

            IppConstants.TAG_TEXT_WITHOUT_LANGUAGE,
            IppConstants.TAG_NAME_WITHOUT_LANGUAGE,
            IppConstants.TAG_KEYWORD,
            IppConstants.TAG_URI,
            IppConstants.TAG_URI_SCHEME,
            IppConstants.TAG_CHARSET,
            IppConstants.TAG_NATURAL_LANGUAGE,
            IppConstants.TAG_MIME_MEDIA_TYPE,
            IppConstants.TAG_MEMBER_ATTR_NAME -> {
                IppValue.TextValue(tag, reader.readUtf8(valueLength))
            }

            IppConstants.TAG_TEXT_WITH_LANGUAGE,
            IppConstants.TAG_NAME_WITH_LANGUAGE -> {
                val raw = reader.readBytes(valueLength)
                IppValue.TextValue(tag, extractWithLanguageText(raw))
            }

            IppConstants.TAG_OCTET_STRING,
            IppConstants.TAG_DATE_TIME -> {
                IppValue.OctetValue(tag, reader.readBytes(valueLength))
            }

            else -> {
                // Unknown value tag: skip payload cleanly without crashing
                reader.skip(valueLength)
                IppValue.UnknownTagValue(tag, valueLength)
            }
        }
    }

    private fun decodeCollection(reader: ByteReader, depth: Int): IppValue.CollectionValue? {
        val members = mutableListOf<IppAttribute>()
        var currentMemberName: String? = null
        var currentMemberValues = mutableListOf<IppValue>()

        fun flushMember() {
            val name = currentMemberName
            if (name != null && currentMemberValues.isNotEmpty()) {
                members.add(IppAttribute(name, currentMemberValues.toList()))
            }
            currentMemberName = null
            currentMemberValues = mutableListOf()
        }

        while (reader.hasRemaining()) {
            val tag = reader.readUnsignedByte()
            if (isDelimiterTag(tag)) {
                return null
            }
            val nameLen = reader.readUnsignedShort()
            if (nameLen > limits.maxNameLength) {
                throw LimitExceededException("Collection-Member-Name überschreitet Limit ($nameLen)")
            }
            if (nameLen > 0) {
                reader.skip(nameLen)
            }
            val valLen = reader.readUnsignedShort()
            if (valLen > limits.maxValueLength) {
                throw LimitExceededException("Collection-Wert überschreitet Limit ($valLen)")
            }

            if (tag == IppConstants.TAG_END_COLLECTION) {
                if (valLen > 0) reader.skip(valLen)
                flushMember()
                return IppValue.CollectionValue(members)
            }

            if (tag == IppConstants.TAG_MEMBER_ATTR_NAME) {
                flushMember()
                currentMemberName = reader.readUtf8(valLen)
                continue
            }

            val value = decodeValue(reader, tag, valLen, depth) ?: return null
            if (currentMemberName != null) {
                if (currentMemberValues.size >= limits.maxValuesPerAttribute) {
                    throw LimitExceededException("Zu viele Werte in Collection-Member")
                }
                currentMemberValues.add(value)
            }
        }
        return null
    }

    private fun extractWithLanguageText(raw: ByteArray): String {
        if (raw.size < 4) return String(raw, StandardCharsets.UTF_8)
        val langLen = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
        val textOffset = 2 + langLen
        if (textOffset + 2 > raw.size) return String(raw, StandardCharsets.UTF_8)
        val textLen = ((raw[textOffset].toInt() and 0xFF) shl 8) or (raw[textOffset + 1].toInt() and 0xFF)
        val start = textOffset + 2
        if (start + textLen > raw.size) return String(raw, StandardCharsets.UTF_8)
        return String(raw, start, textLen, StandardCharsets.UTF_8)
    }

    private fun isDelimiterTag(tag: Int): Boolean = tag in 0x00..0x0F

    private class TruncatedPayloadException(message: String) : Exception(message)
    private class LimitExceededException(message: String) : Exception(message)

    private class ByteReader(private val data: ByteArray) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < data.size

        fun readByte(): Byte {
            ensure(1)
            return data[pos++]
        }

        fun readUnsignedByte(): Int = readByte().toInt() and 0xFF

        fun readShort(): Int {
            ensure(2)
            val v = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            pos += 2
            return v
        }

        fun readUnsignedShort(): Int = readShort()

        fun readInt(): Int {
            ensure(4)
            val v = ((data[pos].toInt() and 0xFF) shl 24) or
                ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
            return v
        }

        fun readBytes(length: Int): ByteArray {
            if (length == 0) return ByteArray(0)
            ensure(length)
            val copy = data.copyOfRange(pos, pos + length)
            pos += length
            return copy
        }

        fun readUtf8(length: Int): String {
            if (length == 0) return ""
            ensure(length)
            val text = String(data, pos, length, StandardCharsets.UTF_8)
            pos += length
            return text
        }

        fun skip(length: Int) {
            if (length == 0) return
            ensure(length)
            pos += length
        }

        private fun ensure(count: Int) {
            if (count < 0 || pos + count > data.size) {
                throw TruncatedPayloadException("erwartet $count Bytes bei Offset $pos/${data.size}")
            }
        }
    }
}
