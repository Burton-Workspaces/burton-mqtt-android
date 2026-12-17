package com.burton.mqtt.data.ble

object ShellyFrames {
    fun lengthPrefix(size: Int): ByteArray {
        require(size >= 0) { "length must be non-negative" }
        return byteArrayOf(
            (size ushr 24).toByte(),
            (size ushr 16).toByte(),
            (size ushr 8).toByte(),
            size.toByte(),
        )
    }

    fun readLength(bytes: ByteArray): Int {
        require(bytes.size >= 4) { "length prefix is 4 bytes" }
        return ((bytes[0].toInt() and 0xff) shl 24) or
            ((bytes[1].toInt() and 0xff) shl 16) or
            ((bytes[2].toInt() and 0xff) shl 8) or
            (bytes[3].toInt() and 0xff)
    }

    fun chunks(payload: ByteArray, chunkSize: Int): List<ByteArray> {
        require(chunkSize > 0) { "chunk size must be positive" }
        if (payload.isEmpty()) return emptyList()
        val out = ArrayList<ByteArray>((payload.size + chunkSize - 1) / chunkSize)
        var index = 0
        while (index < payload.size) {
            val end = minOf(index + chunkSize, payload.size)
            out += payload.copyOfRange(index, end)
            index = end
        }
        return out
    }

    fun jsonString(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (char in value) {
            when (char) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (char.code < 0x20) {
                    out.append("\\u")
                    out.append(char.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(char)
                }
            }
        }
        out.append('"')
        return out.toString()
    }

    fun request(id: Int, method: String, paramsJson: String): String =
        """{"id":$id,"src":"burton","method":${jsonString(method)},"params":$paramsJson}"""

    /**
     * MQTT config object written by Mqtt.SetConfig. Matches the broker enrollment
     * script: ssl_ca is present only when the broker asked for TLS.
     */
    fun mqttConfig(
        server: String,
        user: String,
        pass: String,
        topicPrefix: String,
        tls: Boolean,
    ): String {
        val ssl = if (tls) ""","ssl_ca":"*"""" else ""
        return buildString {
            append("{")
            append(""""enable":true,""")
            append(""""server":${jsonString(server)},""")
            append(""""user":${jsonString(user)},""")
            append(""""pass":${jsonString(pass)},""")
            append(""""topic_prefix":${jsonString(topicPrefix)},""")
            append(""""rpc_ntf":true,""")
            append(""""status_ntf":true,""")
            append(""""enable_control":true""")
            append(ssl)
            append("}")
        }
    }
}
