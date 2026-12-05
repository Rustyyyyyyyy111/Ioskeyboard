package com.example.ime.layout

import com.example.engine.impl.LocalDictionary

data class EmojiItem(
    val glyph: String,
    val keywords: String
)

enum class EmojiCategory(val title: String, val icon: String) {
    RECENT("Gần đây", "🕒"),
    FREQUENT("Thường dùng", "⭐"),
    SMILEYS("Mặt cười", "😀"),
    HANDS("Con người", "👋"),
    NATURE("Thiên nhiên", "🌿"),
    FOOD("Ẩm thực", "☕"),
    ACTIVITIES("Du lịch", "✈️"),
    OBJECTS("Biểu tượng", "💡")
}

object EmojiCatalog {

    val itemsByCategory: Map<EmojiCategory, List<EmojiItem>> = mapOf(
        EmojiCategory.SMILEYS to listOf(
            EmojiItem("😀", "cuoi vui mat cuoi grin smile happy face"),
            EmojiItem("😃", "cuoi tuoi vui ve smile happy big eyes"),
            EmojiItem("😄", "cuoi ha ha vui laugh smile happy"),
            EmojiItem("😁", "cuoi rang ro grin beam teeth"),
            EmojiItem("😅", "cuoi tru mo hoi ngai sweat laugh nervous"),
            EmojiItem("😂", "cuoi ra nuoc mat hai huoc joy laugh tears cry"),
            EmojiItem("🤣", "cuoi lan lon rofl laugh floor"),
            EmojiItem("😊", "cuoi mim am ap blush smile warm"),
            EmojiItem("😇", "thien than ngay tho angel halo innocent"),
            EmojiItem("🙂", "mim cuoi nhe slightly smiling"),
            EmojiItem("😉", "nhay mat wink"),
            EmojiItem("😍", "yeu thich tim mat heart eyes love"),
            EmojiItem("🥰", "yeu thuong hanh phuc love hearts smiling"),
            EmojiItem("😘", "hon yeu kiss love heart"),
            EmojiItem("😋", "ngon them yum delicious tongue"),
            EmojiItem("😎", "ngau kinh ram cool sunglasses"),
            EmojiItem("🤩", "ngac nhien sao lap lanh star struck wow"),
            EmojiItem("🥳", "tiec chuc mung sinh nhat party celebrate birthday"),
            EmojiItem("🤔", "suy nghi thac mac think hmm question"),
            EmojiItem("🤫", "suyt im lang bi mat shush quiet secret"),
            EmojiItem("😴", "ngu buon ngu met sleep tired zzz"),
            EmojiItem("😢", "buon khoc nuoc mat cry sad tear"),
            EmojiItem("😭", "khoc lon buon ba sob cry loud"),
            EmojiItem("😤", "gian tuc angry huff"),
            EmojiItem("🤯", "soc kinh ngac mind blown shocked"),
            EmojiItem("🥺", "nan ni thuong pleading puppy eyes"),
            EmojiItem("😬", "ngai ngan grimace awkward"),
            EmojiItem("🤗", "om than thien hug"),
            EmojiItem("🤭", "che mieng cuoi tham oops giggle"),
            EmojiItem("🫡", "chao ton trong salute respect")
        ),
        EmojiCategory.HANDS to listOf(
            EmojiItem("👋", "vay tay chao tam biet wave hello bye hand"),
            EmojiItem("👍", "thich tuyet ok dong y tot thumbs up yes good"),
            EmojiItem("👎", "khong thich che thumbs down no bad"),
            EmojiItem("👏", "vo tay hoan ho clap applause"),
            EmojiItem("🙌", "an mung tuyet voi hooray hands up"),
            EmojiItem("🙏", "cam on xin chap tay pray thanks please"),
            EmojiItem("🤝", "bat tay hop tac handshake deal agree"),
            EmojiItem("✌️", "hoa binh chien thang peace victory"),
            EmojiItem("🤞", "chuc may man fingers crossed luck"),
            EmojiItem("👌", "on hoan hao ok perfect"),
            EmojiItem("🫶", "trai tim tay yeu thuong heart hands love"),
            EmojiItem("💪", "khoe manh co gang muscle strong flex"),
            EmojiItem("👨‍👩‍👧‍👦", "gia dinh bo me con family parents kids"),
            EmojiItem("👩‍💻", "lap trinh vien lam viec developer coder work"),
            EmojiItem("🙋", "gio tay hoi raise hand question"),
            EmojiItem("🎉", "chuc mung phao giay tiec party confetti celebrate")
        ),
        EmojiCategory.NATURE to listOf(
            EmojiItem("🌸", "hoa anh dao hong cherry blossom flower pink"),
            EmojiItem("🌹", "hoa hong tinh yeu rose flower love"),
            EmojiItem("🌻", "hoa huong duong sunflower"),
            EmojiItem("🌿", "la cay thien nhien xanh herb leaf green nature"),
            EmojiItem("🌳", "cay rung tree forest"),
            EmojiItem("☀️", "mat troi nang thoi tiet sun sunny weather"),
            EmojiItem("🌤️", "nang nhe may partly cloudy sun"),
            EmojiItem("🌧️", "mua may thoi tiet rain cloud weather"),
            EmojiItem("⛈️", "sam set bao thunder storm lightning"),
            EmojiItem("🌈", "cau vong rainbow"),
            EmojiItem("🔥", "lua nong chay fire hot lit flame"),
            EmojiItem("✨", "lap lanh phep thuat sao sparkles magic star"),
            EmojiItem("🌊", "song bien ocean wave sea"),
            EmojiItem("🐶", "cho cun thu cung dog puppy pet"),
            EmojiItem("🐱", "meo thu cung cat kitty pet"),
            EmojiItem("🦋", "buom butterfly")
        ),
        EmojiCategory.FOOD to listOf(
            EmojiItem("☕", "ca phe tra sang coffee cafe tea morning"),
            EmojiItem("🧋", "tra sua tran chau boba bubble tea milk"),
            EmojiItem("🍵", "tra xanh matcha green tea"),
            EmojiItem("🍜", "pho mi bun noodles ramen bowl"),
            EmojiItem("🍚", "com chen rice bowl"),
            EmojiItem("🥖", "banh mi baguette bread"),
            EmojiItem("🍕", "pizza"),
            EmojiItem("🍔", "hamburger burger"),
            EmojiItem("🍣", "sushi"),
            EmojiItem("🍰", "banh ngot sinh nhat cake dessert birthday"),
            EmojiItem("🍓", "dau tay trai cay strawberry fruit"),
            EmojiItem("🥭", "xoai trai cay mango fruit"),
            EmojiItem("🍺", "bia nang ly beer cheers"),
            EmojiItem("🥂", "ruou chuc mung champagne toast cheers")
        ),
        EmojiCategory.ACTIVITIES to listOf(
            EmojiItem("✈️", "may bay du lich bay airplane flight travel"),
            EmojiItem("🚗", "o to xe hoi lai xe car drive"),
            EmojiItem("🏍️", "xe may motorbike scooter"),
            EmojiItem("🚀", "ten lua phong rocket launch space"),
            EmojiItem("🏠", "nha o home house"),
            EmojiItem("🏢", "van phong cong ty toa nha office work building"),
            EmojiItem("⚽", "bong da the thao soccer football sport"),
            EmojiItem("🎮", "choi game tay cam game controller gaming"),
            EmojiItem("🎵", "am nhac bai hat music note song"),
            EmojiItem("📸", "may anh chup anh camera photo"),
            EmojiItem("💻", "may tinh laptop computer"),
            EmojiItem("📱", "dien thoai phone iphone smartphone"),
            EmojiItem("🇻🇳", "viet nam co vietnam flag vn"),
            EmojiItem("🇺🇸", "my co hoa ky usa flag us")
        ),
        EmojiCategory.OBJECTS to listOf(
            EmojiItem("❤️", "trai tim do yeu red heart love"),
            EmojiItem("🧡", "trai tim cam orange heart"),
            EmojiItem("💛", "trai tim vang yellow heart"),
            EmojiItem("💚", "trai tim xanh la green heart"),
            EmojiItem("💙", "trai tim xanh duong blue heart"),
            EmojiItem("💜", "trai tim tim purple heart"),
            EmojiItem("🤍", "trai tim trang white heart"),
            EmojiItem("✅", "xac nhan xong dung check done yes"),
            EmojiItem("❌", "sai huy bo cross cancel no"),
            EmojiItem("⚠️", "canh bao chu y warning alert"),
            EmojiItem("💡", "y tuong bong den sang idea bulb light"),
            EmojiItem("🔒", "khoa bao mat rieng tu lock secure privacy"),
            EmojiItem("📌", "ghim pin"),
            EmojiItem("📝", "ghi chu viet note memo write"),
            EmojiItem("📅", "lich hen ngay calendar schedule date"),
            EmojiItem("⏰", "bao thuc dong ho gio alarm clock time"),
            EmojiItem("💯", "diem muoi hoan hao 100 percent perfect"),
            EmojiItem("⭐", "ngoi sao yeu thich star favorite")
        )
    )

    val allSearchable: List<EmojiItem> by lazy {
        itemsByCategory.values.flatten().distinctBy { it.glyph }
    }

    fun search(query: String): List<EmojiItem> {
        val q = LocalDictionary.stripVietnameseDiacritics(query.trim()).lowercase()
        if (q.isEmpty()) return allSearchable
        return allSearchable.filter { it.keywords.contains(q) || it.glyph.contains(query.trim()) }
    }
}
