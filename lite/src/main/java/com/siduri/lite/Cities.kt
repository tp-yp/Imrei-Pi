package com.siduri.lite

data class City(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val elevation: Double,
    val tz: String,
    val israel: Boolean,
)

object Cities {
    private const val IL = "Asia/Jerusalem"

    val all = listOf(
        City("jerusalem", "ירושלים", 31.778, 35.235, 754.0, IL, true),
        City("bnei_brak", "בני ברק", 32.0807, 34.8338, 30.0, IL, true),
        City("tel_aviv", "תל אביב", 32.0853, 34.7818, 20.0, IL, true),
        City("petah_tikva", "פתח תקווה", 32.0840, 34.8878, 50.0, IL, true),
        City("elad", "אלעד", 32.0520, 34.9510, 150.0, IL, true),
        City("modiin_illit", "מודיעין עילית", 31.9330, 35.0420, 300.0, IL, true),
        City("beitar_illit", "ביתר עילית", 31.6960, 35.1150, 700.0, IL, true),
        City("beit_shemesh", "בית שמש", 31.7470, 34.9881, 300.0, IL, true),
        City("haifa", "חיפה", 32.7940, 34.9896, 50.0, IL, true),
        City("netanya", "נתניה", 32.3215, 34.8532, 30.0, IL, true),
        City("raanana", "רעננה", 32.1848, 34.8713, 60.0, IL, true),
        City("rehovot", "רחובות", 31.8928, 34.8113, 50.0, IL, true),
        City("ashdod", "אשדוד", 31.8014, 34.6435, 20.0, IL, true),
        City("ashkelon", "אשקלון", 31.6688, 34.5743, 30.0, IL, true),
        City("kiryat_gat", "קרית גת", 31.6100, 34.7642, 120.0, IL, true),
        City("netivot", "נתיבות", 31.4210, 34.5880, 140.0, IL, true),
        City("beer_sheva", "באר שבע", 31.2518, 34.7913, 280.0, IL, true),
        City("safed", "צפת", 32.9646, 35.4960, 850.0, IL, true),
        City("tiberias", "טבריה", 32.7940, 35.5300, 0.0, IL, true),
        City("new_york", "ניו יורק", 40.7128, -74.0060, 0.0, "America/New_York", false),
        City("lakewood", "לייקווד", 40.0821, -74.2097, 0.0, "America/New_York", false),
        City("monsey", "מונסי", 41.1112, -74.0685, 0.0, "America/New_York", false),
        City("miami", "מיאמי", 25.7617, -80.1918, 0.0, "America/New_York", false),
        City("chicago", "שיקגו", 41.8781, -87.6298, 0.0, "America/Chicago", false),
        City("los_angeles", "לוס אנג'לס", 34.0522, -118.2437, 0.0, "America/Los_Angeles", false),
        City("montreal", "מונטריאול", 45.5017, -73.5673, 0.0, "America/Toronto", false),
        City("toronto", "טורונטו", 43.6532, -79.3832, 0.0, "America/Toronto", false),
        City("london", "לונדון", 51.5074, -0.1278, 0.0, "Europe/London", false),
        City("manchester", "מנצ'סטר", 53.4808, -2.2426, 0.0, "Europe/London", false),
        City("antwerp", "אנטוורפן", 51.2194, 4.4025, 0.0, "Europe/Brussels", false),
        City("paris", "פריז", 48.8566, 2.3522, 0.0, "Europe/Paris", false),
        City("moscow", "מוסקבה", 55.7558, 37.6173, 0.0, "Europe/Moscow", false),
        City("johannesburg", "יוהנסבורג", -26.2041, 28.0473, 0.0, "Africa/Johannesburg", false),
        City("buenos_aires", "בואנוס איירס", -34.6037, -58.3816, 0.0, "America/Argentina/Buenos_Aires", false),
        City("melbourne", "מלבורן", -37.8136, 144.9631, 0.0, "Australia/Melbourne", false),
    )

    fun byId(id: String): City? = all.firstOrNull { it.id == id }
}
