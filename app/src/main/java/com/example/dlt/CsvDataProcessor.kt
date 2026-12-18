package com.example.dlt

import com.example.crypto.QuantumCryptoEngine

object CsvDataProcessor {

    private val piiKeywords = listOf(
        "email", "e-mail", "phone", "mobile", "address", "street", "zip", "postal",
        "name", "buyer", "customer", "card", "payment", "ip", "ssn", "account"
    )

    fun parseCsv(
        fileName: String,
        rawCsvText: String,
        selectedPlatform: DataSourcePlatform? = null
    ): Result<CsvParsePreview> {
        val lines = rawCsvText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.size < 2) {
            return Result.failure(
                IllegalArgumentException("CSV must include a header row and at least 1 data row.")
            )
        }

        val headers = splitCsvLine(lines.first()).map { it.trim().ifEmpty { "column" } }
        val dataLines = lines.drop(1)
        val detectedPlatform = selectedPlatform ?: detectPlatform(fileName, headers)

        val piiIndices = mutableSetOf<Int>()
        val redactedNames = mutableListOf<String>()
        headers.forEachIndexed { idx, header ->
            val lower = header.lowercase()
            if (piiKeywords.any { kw -> lower.contains(kw) }) {
                piiIndices.add(idx)
                redactedNames.add(header)
            }
        }

        val sanitizedRows = dataLines.take(25).map { line ->
            val cells = splitCsvLine(line)
            headers.mapIndexed { idx, _ ->
                val rawVal = cells.getOrElse(idx) { "" }.trim()
                if (idx in piiIndices && rawVal.isNotEmpty()) {
                    "sha3:${QuantumCryptoEngine.sha3_256Hex(rawVal).take(10)}"
                } else {
                    rawVal
                }
            }.joinToString(",")
        }

        val rawBytes = rawCsvText.toByteArray(Charsets.UTF_8).size.toLong()
        val rowCount = dataLines.size
        val estimatedCredits = calculateCredits(rowCount, rawBytes)
        val payloadSha3 = QuantumCryptoEngine.sha3_256Hex(rawCsvText)

        val summaryPayload = buildString {
            append("platform=${detectedPlatform.name};")
            append("file=$fileName;")
            append("rows=$rowCount;")
            append("bytes=$rawBytes;")
            append("cols=${headers.joinToString("|")};")
            append("pii_redacted=${redactedNames.size};")
            append("sample_sha3=${QuantumCryptoEngine.sha3_256Hex(sanitizedRows.joinToString("\n")).take(24)}")
        }

        return Result.success(
            CsvParsePreview(
                fileName = fileName,
                platform = detectedPlatform,
                rowCount = rowCount,
                columnCount = headers.size,
                dataBytes = rawBytes,
                headers = headers,
                redactedPiiColumns = redactedNames,
                estimatedCredits = estimatedCredits,
                payloadSha3 = payloadSha3,
                sanitizedSummaryPayload = summaryPayload
            )
        )
    }

    fun calculateCredits(rowCount: Int, dataBytes: Long): Long {
        if (rowCount <= 0 && dataBytes <= 0L) return 0L
        // 1.250 SAFETH per valid row + 0.010 SAFETH per 128 bytes (in micro-SAFETH, 1000 = 1.000 SAFETH)
        return (rowCount * 1250L) + ((dataBytes / 128L).coerceAtLeast(1L) * 10L)
    }

    fun detectPlatform(fileName: String, headers: List<String>): DataSourcePlatform {
        val hay = (fileName + " " + headers.joinToString(" ")).lowercase()
        return when {
            hay.contains("asin") || hay.contains("amazon") || hay.contains("fulfillment") -> DataSourcePlatform.AMAZON
            hay.contains("ebay") || hay.contains("item number") || hay.contains("bid") -> DataSourcePlatform.EBAY
            hay.contains("temu") || hay.contains("goods_id") || hay.contains("parcel") -> DataSourcePlatform.TEMU
            hay.contains("facebook") || hay.contains("advertiser") || hay.contains("off-facebook") -> DataSourcePlatform.FACEBOOK
            else -> DataSourcePlatform.AMAZON
        }
    }

    fun generateSampleCsv(platform: DataSourcePlatform): Pair<String, String> {
        return when (platform) {
            DataSourcePlatform.AMAZON -> "amazon_retail_history.csv" to """
                Order ID,Order Date,ASIN,Category,Product Name,Quantity,Item Total,Shipping City,Customer Email
                114-8923411-90234,2026-10-04,B09V3KXJPB,Electronics,USB-C NVMe Enclosure,1,39.99,Austin,user1@example.com
                114-5102944-11820,2026-10-12,B08N5WRWNW,Home Office,Ergonomic Desk Lamp,2,54.50,Austin,user1@example.com
                114-3309182-77412,2026-10-28,B0B7CPSN2K,Accessories,Braided Thunderbolt Cable,1,24.00,Austin,user1@example.com
                114-7741092-55190,2026-11-09,B07ZPKBL9V,Hardware,Hardware Security Key,1,45.00,Austin,user1@example.com
                114-6620194-33019,2026-11-22,B09G9FPHY6,Audio,Studio Monitor Headphones,1,129.00,Austin,user1@example.com
            """.trimIndent()

            DataSourcePlatform.EBAY -> "ebay_marketplace_orders.csv" to """
                Item Number,Sale Date,Category,Listing Title,Condition,Quantity,Total Price,Buyer Zip,Buyer Name
                285401928311,2026-10-03,Networking,Managed 8-Port PoE Switch,Used,1,68.00,94107,A. Mercer
                285409112044,2026-10-19,Computing,ECC DDR5 Server Module 32GB,Open Box,2,142.00,94107,A. Mercer
                285418220911,2026-11-02,Tools,Precision Torque Driver Set,New,1,36.50,94107,A. Mercer
                285429810334,2026-11-18,Components,Raspberry Pi Compute Carrier,New,1,79.00,94107,A. Mercer
            """.trimIndent()

            DataSourcePlatform.TEMU -> "temu_order_export.csv" to """
                Order Reference,Purchase Timestamp,Goods_ID,Department,Item Description,Qty,Amount USD,Delivery Address
                TM-90281722,2026-10-07T14:22:00Z,TMG-44019,Storage,Modular Cable Organizer Box,3,14.85,412 Market St
                TM-90319044,2026-10-21T09:10:00Z,TMG-77210,Lighting,LED Desk Light Strip,2,18.40,412 Market St
                TM-90401182,2026-11-05T19:45:00Z,TMG-11904,Office,Aluminum Laptop Stand,1,21.90,412 Market St
                TM-90522019,2026-11-19T11:08:00Z,TMG-88321,Electronics,Magnetic SSD Travel Case,2,16.20,412 Market St
            """.trimIndent()

            DataSourcePlatform.FACEBOOK, DataSourcePlatform.SYSTEM -> "facebook_ad_activity.csv" to """
                Event Timestamp,Advertiser Name,Interaction Type,Topic Category,Surface,Account Email,Device IP
                2026-10-05T18:12:00Z,CloudSec Systems,Page View,Enterprise Security,Feed,member@example.com,198.51.100.42
                2026-10-14T20:41:00Z,Nordic Gear Co,Link Click,Outdoor Apparel,Reels,member@example.com,198.51.100.42
                2026-10-29T12:05:00Z,DevBoard Labs,Custom Audience,Embedded Hardware,Feed,member@example.com,198.51.100.42
                2026-11-11T08:30:00Z,PixelCraft Studio,Ad Impression,Design Tools,Marketplace,member@example.com,198.51.100.42
                2026-11-24T16:55:00Z,VoltGrid Home,Purchase Event,Smart Energy,Feed,member@example.com,198.51.100.42
            """.trimIndent()
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }
}
