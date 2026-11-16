package com.orbit.app

/** Local lookup for Pakistani and Yemeni cities, so they are always findable and offline-friendly. */
data class CityInfo(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
) {
    val display: String
        get() = "$name, $country"
}

object RegionCities {
    val list: List<CityInfo> = listOf(
        // Pakistan — Asia/Karachi
        CityInfo("Karachi", "Pakistan", 24.8608, 67.0104, "Asia/Karachi"),
        CityInfo("Lahore", "Pakistan", 31.5497, 74.3436, "Asia/Karachi"),
        CityInfo("Islamabad", "Pakistan", 33.6844, 73.0479, "Asia/Karachi"),
        CityInfo("Rawalpindi", "Pakistan", 33.6008, 73.0583, "Asia/Karachi"),
        CityInfo("Faisalabad", "Pakistan", 31.4180, 73.0790, "Asia/Karachi"),
        CityInfo("Peshawar", "Pakistan", 34.0151, 71.5250, "Asia/Karachi"),
        CityInfo("Multan", "Pakistan", 30.1575, 71.5249, "Asia/Karachi"),
        CityInfo("Quetta", "Pakistan", 30.1798, 66.9750, "Asia/Karachi"),
        CityInfo("Hyderabad", "Pakistan", 25.3960, 68.3721, "Asia/Karachi"),
        CityInfo("Sialkot", "Pakistan", 32.4945, 74.5229, "Asia/Karachi"),
        CityInfo("Gujranwala", "Pakistan", 32.1877, 74.1945, "Asia/Karachi"),
        CityInfo("Bahawalpur", "Pakistan", 29.3957, 71.6833, "Asia/Karachi"),
        CityInfo("Sargodha", "Pakistan", 32.0836, 72.6711, "Asia/Karachi"),
        CityInfo("Sukkur", "Pakistan", 27.7133, 68.8562, "Asia/Karachi"),
        CityInfo("Larkana", "Pakistan", 27.5584, 68.2116, "Asia/Karachi"),
        CityInfo("Mardan", "Pakistan", 34.1977, 72.0426, "Asia/Karachi"),
        CityInfo("Abbottabad", "Pakistan", 34.1688, 73.2215, "Asia/Karachi"),
        CityInfo("Gujrat", "Pakistan", 32.5731, 74.0785, "Asia/Karachi"),
        CityInfo("Jhelum", "Pakistan", 32.9405, 73.7277, "Asia/Karachi"),
        CityInfo("Sheikhupura", "Pakistan", 31.7167, 73.9850, "Asia/Karachi"),
        CityInfo("Bannu", "Pakistan", 32.9928, 70.6032, "Asia/Karachi"),
        CityInfo("Kohat", "Pakistan", 33.5854, 71.4372, "Asia/Karachi"),
        CityInfo("Nawabshah", "Pakistan", 26.2448, 68.4101, "Asia/Karachi"),
        CityInfo("Mirpur Khas", "Pakistan", 25.5269, 69.0106, "Asia/Karachi"),
        CityInfo("Rahim Yar Khan", "Pakistan", 28.4216, 70.2975, "Asia/Karachi"),
        // Yemen — Asia/Aden
        CityInfo("Sana'a", "Yemen", 15.3694, 44.1910, "Asia/Aden"),
        CityInfo("Aden", "Yemen", 12.7855, 45.0187, "Asia/Aden"),
        CityInfo("Taiz", "Yemen", 13.5776, 44.0185, "Asia/Aden"),
        CityInfo("Al Hudaydah", "Yemen", 14.7978, 42.9540, "Asia/Aden"),
        CityInfo("Mukalla", "Yemen", 14.5422, 49.1300, "Asia/Aden"),
        CityInfo("Ibb", "Yemen", 13.9667, 44.1833, "Asia/Aden"),
        CityInfo("Zinjibar", "Yemen", 13.1333, 45.3833, "Asia/Aden"),
        CityInfo("Seiyun", "Yemen", 15.9425, 48.7833, "Asia/Aden"),
        CityInfo("Marib", "Yemen", 15.4599, 45.3265, "Asia/Aden"),
        CityInfo("Dhamar", "Yemen", 14.5425, 44.4007, "Asia/Aden"),
        CityInfo("Al Mukha", "Yemen", 13.3169, 43.2498, "Asia/Aden"),
        CityInfo("Sayhut", "Yemen", 14.2167, 52.1833, "Asia/Aden"),
    )

    /** Local name/country substring match — instant, works offline. */
    fun search(query: String, limit: Int = 6): List<CityInfo> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        return list.filter { it.name.lowercase().startsWith(q) || it.display.lowercase().contains(q) }
            .take(limit)
    }
}
