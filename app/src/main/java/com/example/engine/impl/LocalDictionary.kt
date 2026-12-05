package com.example.engine.impl

import java.text.Normalizer

/**
 * Compact, zero-disk-I/O offline lexicon covering high-frequency Vietnamese syllables/words,
 * English everyday vocabulary, common typos, and next-word bigrams.
 */
object LocalDictionary {

    val englishWords: Map<String, Int> = mapOf(
        "the" to 1000, "be" to 960, "to" to 950, "of" to 940, "and" to 930, "a" to 920,
        "in" to 910, "that" to 900, "have" to 890, "i" to 885, "it" to 880, "for" to 870,
        "not" to 860, "on" to 850, "with" to 840, "he" to 830, "as" to 820, "you" to 815,
        "do" to 810, "at" to 800, "this" to 795, "but" to 790, "his" to 780, "by" to 770,
        "from" to 765, "they" to 760, "we" to 755, "say" to 750, "her" to 745, "she" to 740,
        "or" to 735, "an" to 730, "will" to 725, "my" to 720, "one" to 715, "all" to 710,
        "would" to 705, "there" to 700, "their" to 695, "what" to 690, "so" to 685, "up" to 680,
        "out" to 675, "if" to 670, "about" to 665, "who" to 660, "get" to 655, "which" to 650,
        "go" to 645, "me" to 640, "when" to 635, "make" to 630, "can" to 625, "like" to 620,
        "time" to 615, "no" to 610, "just" to 605, "him" to 600, "know" to 595, "take" to 590,
        "people" to 585, "into" to 580, "year" to 575, "your" to 570, "good" to 565, "some" to 560,
        "could" to 555, "them" to 550, "see" to 545, "other" to 540, "than" to 535, "then" to 530,
        "now" to 525, "look" to 520, "only" to 515, "come" to 510, "its" to 505, "over" to 500,
        "think" to 495, "also" to 490, "back" to 485, "after" to 480, "use" to 475, "two" to 470,
        "how" to 465, "our" to 460, "work" to 455, "first" to 450, "well" to 445, "way" to 440,
        "even" to 435, "new" to 430, "want" to 425, "because" to 420, "any" to 415, "these" to 410,
        "give" to 405, "day" to 400, "most" to 395, "us" to 390, "hello" to 480, "thanks" to 470,
        "thank" to 470, "please" to 460, "sorry" to 430, "morning" to 420, "night" to 410,
        "today" to 430, "tomorrow" to 400, "keyboard" to 390, "android" to 385, "phone" to 380,
        "message" to 375, "meeting" to 370, "project" to 365, "update" to 360, "great" to 440,
        "happy" to 410, "love" to 430, "home" to 420, "office" to 355, "email" to 395,
        "search" to 365, "translate" to 350, "settings" to 345, "privacy" to 340, "offline" to 335,
        "fast" to 360, "smooth" to 340, "clean" to 350, "world" to 380, "write" to 365,
        "type" to 360, "typing" to 350, "ready" to 370, "done" to 380, "send" to 375,
        "going" to 390, "doing" to 380, "working" to 370, "looking" to 365, "awesome" to 355,
        "really" to 410, "actually" to 355, "already" to 360, "always" to 370, "never" to 375,
        "should" to 400, "where" to 420, "here" to 430, "right" to 420, "sure" to 410,
        "yes" to 450, "okay" to 440, "nice" to 400, "best" to 390, "better" to 385,
        "friend" to 360, "family" to 355, "water" to 340, "coffee" to 350, "music" to 345,
        "house" to 350, "school" to 345, "story" to 340, "night" to 410, "light" to 360,
        "sound" to 345, "place" to 355, "heart" to 360, "smile" to 340, "peace" to 330
    )

    val vietnameseWords: Map<String, Int> = mapOf(
        "và" to 1000, "là" to 990, "của" to 980, "có" to 970, "không" to 960, "được" to 950,
        "trong" to 940, "một" to 930, "những" to 920, "người" to 915, "cho" to 910, "với" to 900,
        "các" to 890, "để" to 880, "này" to 870, "khi" to 860, "tôi" to 855, "bạn" to 850,
        "mình" to 845, "anh" to 840, "em" to 835, "chị" to 820, "rất" to 815, "nhiều" to 810,
        "như" to 805, "về" to 800, "từ" to 795, "nhưng" to 790, "đã" to 785, "sẽ" to 780,
        "đang" to 775, "cũng" to 770, "còn" to 765, "nếu" to 760, "làm" to 755, "đi" to 750,
        "đến" to 745, "ra" to 740, "vào" to 735, "lên" to 730, "xuống" to 725, "lại" to 720,
        "hơn" to 715, "nhất" to 710, "chỉ" to 705, "nên" to 700, "thì" to 695, "mà" to 690,
        "cần" to 685, "muốn" to 680, "biết" to 675, "thấy" to 670, "nói" to 665, "viết" to 660,
        "đọc" to 655, "nghe" to 650, "nhớ" to 645, "yêu" to 640, "thích" to 635, "vui" to 630,
        "buồn" to 620, "tốt" to 640, "đẹp" to 630, "hay" to 635, "mới" to 645, "cũ" to 610,
        "lớn" to 625, "nhỏ" to 620, "nhanh" to 630, "chậm" to 600, "chào" to 700, "cảm" to 690,
        "ơn" to 690, "xin" to 680, "lỗi" to 670, "hôm" to 675, "nay" to 685, "mai" to 665,
        "qua" to 660, "giờ" to 670, "phút" to 630, "ngày" to 680, "tháng" to 640, "năm" to 670,
        "việt" to 690, "nam" to 685, "tiếng" to 680, "nhà" to 665, "trường" to 660, "học" to 670,
        "việc" to 675, "công" to 655, "ty" to 650, "tiền" to 645, "ăn" to 660, "uống" to 640,
        "ngủ" to 635, "chơi" to 630, "xem" to 650, "mua" to 640, "bán" to 620, "gửi" to 645,
        "nhận" to 640, "hỏi" to 635, "trả" to 630, "lời" to 635, "chuyện" to 650, "quyển" to 610,
        "quyền" to 620, "giường" to 615, "tưởng" to 625, "khuya" to 605, "thủy" to 615, "hòa" to 625,
        "hoà" to 625, "thuỷ" to 615, "khoẻ" to 620, "khỏe" to 620, "chạy" to 610, "nước" to 650,
        "sáng" to 655, "tối" to 645, "trưa" to 620, "chiều" to 635, "cuộc" to 630, "sống" to 640,
        "gia" to 635, "đình" to 635, "bè" to 610, "thương" to 630, "những" to 920, "chúc" to 640,
        "nguyễn" to 680, "trần" to 640, "lê" to 635, "phạm" to 630, "hoàng" to 630,
        "điện" to 640, "thoại" to 635, "tin" to 645, "nhắn" to 640, "bàn" to 630, "phím" to 630,
        "ứng" to 625, "dụng" to 625, "bảo" to 635, "mật" to 630, "dịch" to 625, "đúng" to 650,
        "sai" to 615, "rồi" to 680, "chưa" to 665, "xong" to 655, "luôn" to 645, "nhé" to 670,
        "nha" to 650, "ạ" to 660, "ơi" to 660, "sao" to 650, "gì" to 680, "đâu" to 665,
        "nào" to 655, "ai" to 650, "bao" to 640, "nhiêu" to 620, "mấy" to 630, "tất" to 625,
        "cả" to 640, "mọi" to 645, "thứ" to 635, "cách" to 630, "vậy" to 650, "thế" to 655
    )

    val allWords: Map<String, Int> by lazy {
        LinkedHashMap<String, Int>(englishWords.size + vietnameseWords.size).apply {
            putAll(vietnameseWords)
            putAll(englishWords)
        }
    }

    val commonTypos: Map<String, String> = mapOf(
        "teh" to "the", "recieve" to "receive", "seperate" to "separate", "occured" to "occurred",
        "definately" to "definitely", "untill" to "until", "wich" to "which", "thier" to "their",
        "becuase" to "because", "beleive" to "believe", "freind" to "friend", "goverment" to "government",
        "tommorow" to "tomorrow", "wierd" to "weird", "accomodate" to "accommodate",
        "langauge" to "language", "keybaord" to "keyboard", "mesage" to "message", "adress" to "address",
        "khong" to "không", "duoc" to "được", "nguoi" to "người", "tieng" to "tiếng",
        "viet" to "việt", "chao" to "chào", "cam" to "cảm", "giuong" to "giường",
        "truong" to "trường", "chuyen" to "chuyện", "quyen" to "quyền", "tuong" to "tưởng"
    )

    val nextWordBigrams: Map<String, List<String>> = mapOf(
        "chào" to listOf("bạn", "anh", "em"),
        "cảm" to listOf("ơn", "thấy", "nhận"),
        "xin" to listOf("chào", "lỗi", "phép"),
        "hôm" to listOf("nay", "qua", "kia"),
        "ngày" to listOf("mai", "nay", "mới"),
        "tiếng" to listOf("việt", "anh", "nói"),
        "việt" to listOf("nam", "hóa", "ngữ"),
        "bạn" to listOf("có", "khỏe", "đang"),
        "mình" to listOf("đang", "sẽ", "cũng"),
        "tôi" to listOf("đang", "muốn", "là"),
        "không" to listOf("có", "sao", "biết"),
        "thank" to listOf("you", "god", "goodness"),
        "good" to listOf("morning", "night", "work"),
        "see" to listOf("you", "soon", "later"),
        "how" to listOf("are", "to", "about"),
        "i" to listOf("am", "have", "will"),
        "we" to listOf("are", "can", "will"),
        "please" to listOf("let", "check", "send"),
        "on" to listOf("my", "the", "time"),
        "in" to listOf("the", "this", "my")
    )

    fun stripVietnameseDiacritics(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when (c) {
                'đ' -> sb.append('d')
                'Đ' -> sb.append('D')
                else -> if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) {
                    sb.append(c)
                }
            }
        }
        return sb.toString()
    }
}
