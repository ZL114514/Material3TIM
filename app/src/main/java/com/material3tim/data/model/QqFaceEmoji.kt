package com.material3tim.data.model

/**
 * QQ 系统小黄脸（FaceElement.faceText）→ Unicode emoji。
 *
 * 名字来自 TIM 4.1.0 `QQSysFaceUtil.getFaceDescription()` 的完整 146 项表；
 * 没收录的名字由调用方回退成 `[名字]`。超级表情没有官方 Unicode，单独用近似值。
 */
object QqFaceEmoji {

    val unicode: Map<String, String> = mapOf(
        "微笑" to "😊", "撇嘴" to "😒", "色" to "😍", "发呆" to "😳",
        "得意" to "😎", "害羞" to "☺️", "闭嘴" to "🤐", "睡" to "😴",
        "大哭" to "😭", "尴尬" to "😅", "发怒" to "😡", "调皮" to "😜",
        "呲牙" to "😁", "难过" to "🙁", "酷" to "😎", "冷汗" to "😰",
        "抓狂" to "😫", "吐" to "🤮", "偷笑" to "🤭", "可爱" to "😊",
        "白眼" to "🙄", "傲慢" to "😤", "饥饿" to "🤤", "困" to "😪",
        "惊恐" to "😨", "流汗" to "😓", "憨笑" to "😃", "悠闲" to "😌",
        "奋斗" to "💪", "咒骂" to "🤬", "疑问" to "❓", "嘘" to "🤫",
        "晕" to "😵", "折磨" to "😖", "衰" to "😞", "骷髅" to "💀",
        "敲打" to "🔨", "再见" to "👋", "擦汗" to "😅", "抠鼻" to "🤏",
        "鼓掌" to "👏", "糗大了" to "😳", "坏笑" to "😏", "左哼哼" to "😤",
        "右哼哼" to "😤", "哈欠" to "🥱", "鄙视" to "😒", "委屈" to "🥺",
        "快哭了" to "🥹", "阴险" to "😈", "右亲亲" to "😘", "左亲亲" to "😘",
        "吓" to "😱", "可怜" to "🥺", "眨眼睛" to "😉", "笑哭" to "😂",
        "doge" to "🐶", "泪奔" to "😭", "无奈" to "😑", "托腮" to "🤔",
        "卖萌" to "🥺", "斜眼笑" to "😏", "喷血" to "🤯", "小纠结" to "😣",
        "我最美" to "💃", "脑阔疼" to "🤕", "沧桑" to "😩", "捂脸" to "🤦",
        "辣眼睛" to "🙈", "哦哟" to "😲", "头秃" to "👨‍🦲", "问号脸" to "❓",
        "暗中观察" to "👀", "emm" to "🤔", "吃瓜" to "🍉", "呵呵哒" to "🙂",
        "汪汪" to "🐶", "喵喵" to "🐱", "牛气冲天" to "🐮", "无眼笑" to "😆",
        "敬礼" to "🫡", "狂笑" to "😆", "面无表情" to "😐", "摸鱼" to "🐟",
        "摸锦鲤" to "🐟", "魔鬼笑" to "😈", "哦" to "😮", "睁眼" to "😳",
        "期待" to "🤩", "拜谢" to "🙇", "元宝" to "🪙", "牛啊" to "🐮",
        "胖三斤" to "🐷", "嫌弃" to "😒", "举牌牌" to "🪧", "豹富" to "🐆",
        "拜托" to "🙏", "耶" to "✌️", "666" to "🔥", "尊嘟假嘟" to "😲",
        "咦" to "😯", "裂开" to "💔", "收到" to "👌", "虎虎生威" to "🐯",
        "大展宏兔" to "🐰", "右拜年" to "🧧", "左拜年" to "🧧", "拿到红包" to "🧧",
        "拥抱" to "🤗", "爱心" to "❤️", "玫瑰" to "🌹", "凋谢" to "🥀",
        "幽灵" to "👻", "爆筋" to "😤", "示爱" to "😘", "心碎" to "💔",
        "咖啡" to "☕", "羊驼" to "🦙", "赞" to "👍", "OK" to "👌",
        "抱拳" to "🙏", "握手" to "🤝", "勾引" to "😉", "胜利" to "✌️",
        "拳头" to "👊", "差劲" to "👎", "踩" to "👎", "NO" to "🙅",
        "点赞" to "👍", "我酸了" to "🍋", "猪头" to "🐷", "菜刀" to "🔪",
        "刀" to "🔪", "手枪" to "🔫", "茶" to "🍵", "便便" to "💩",
        "喝彩" to "🎉", "棒棒糖" to "🍭", "西瓜" to "🍉", "发抖" to "🥶",
        "转圈" to "🌀", "爱情" to "💕", "跳跳" to "🕺", "怄火" to "😤",
        "挥手" to "👋", "飞吻" to "😘",
    )

    /**
     * 超级表情没有官方 Unicode，只做“像什么”的近似映射用于正文/预览；
     * 发送时仍按 serverId 发真实超级表情。
     */
    val superUnicode: Map<String, String> = mapOf(
        "续标识" to "🔘", "摇花手" to "👋", "自信学霸" to "🤓", "硬撑" to "😣",
        "给你一拳" to "👊", "不是吧" to "😮", "大怨种" to "😩", "菜汪" to "🥬🐶",
        "太好笑" to "😂", "太头秃" to "👨‍🦲", "太气了" to "😡", "略略略" to "😝",
        "偷感" to "🥷", "崇拜" to "🤩", "吃糖" to "🍬", "头秃" to "👨‍🦲",
        "饥饿" to "🤤", "握手" to "🤝", "捂脸" to "🤦", "呲牙" to "😁",
        "智齿" to "😁", "摊手" to "🤷", "打脸" to "🤦", "摸头" to "🤚",
    )

    /**
     * 没有单一 emoji 能准确表达的表情，用组合文本；只影响通知/摘要显示，
     * 发送时仍按 serverId 还原真实表情。
     */
    val composite: Map<String, String> = mapOf(
        "菜汪" to "🥬🐶",
        "摇花手" to "💃👋",
        "自信学霸" to "📚🤓",
        "硬撑" to "😣💪",
        "给你一拳" to "👊💥",
        "不是吧" to "😮❓",
        "大怨种" to "😩💢",
        "太好笑" to "🤣😂",
        "太头秃" to "😱👨‍🦲",
        "太气了" to "😡💢",
        "略略略" to "😝👅",
        "偷感" to "🥷🤫",
        "崇拜" to "🤩✨",
        "吃糖" to "😋🍬",
        "头秃" to "😩👨‍🦲",
        "饥饿" to "🤤🍚",
        "智齿" to "🦷😁",
        "摊手" to "🤷‍♂️",
        "打脸" to "🤦‍♂️",
        "摸头" to "🤚😊",
        "牛气冲天" to "🐮🚀",
        "摸鱼" to "🐟💼",
        "摸锦鲤" to "🐟🍀",
        "胖三斤" to "🐷⚖️",
        "豹富" to "🐆💰",
        "尊嘟假嘟" to "🤔❓",
        "裂开" to "🫠💔",
        "虎虎生威" to "🐯💪",
        "大展宏兔" to "🐰🚀",
        "牛啊" to "🐮👍",
    )

    // RemoteInput choice 只能带文本：用不可见零宽字符携带 serverId，点选后反查发送真超级表情。
    private const val MARK_START = "\u200B\u200C"
    private const val MARK_END = "\u200C\u200B"

    fun encodeChoice(display: String, serverId: Int): String {
        if (serverId <= 0) return display
        val bits = buildString(16) {
            for (bit in 0 until 16) {
                append(if ((serverId shr bit) and 1 == 1) '\u200C' else '\u200B')
            }
        }
        return "$display$MARK_START$bits$MARK_END"
    }

    /**
     * 解码 [encodeChoice] 的 serverId。
     *
     * 注意：bits 本身就是由 ZWSP/ZWJ 组成，内部可能出现和 [MARK_END] 相同的
     * 「ZWJ+ZWSP」组合（每个最高位后面都必然有一个 0）。如果从前往后找结束标记，
     * 会在 bits 中间提前截断，导致所有表情都解码成错误 id（之前快捷回复发错脸的原因）。
     * 所以结束标记必须从字符串末尾找，并校验中间正好是 16 个 bit。
     */
    fun decodeChoice(text: String): Pair<String, Int>? {
        val start = text.indexOf(MARK_START)
        if (start < 0) return null
        val end = text.lastIndexOf(MARK_END)
        if (end < start + MARK_START.length) return null
        val bits = text.substring(start + MARK_START.length, end)
        if (bits.length != 16 || bits.any { it != '\u200B' && it != '\u200C' }) return null
        var id = 0
        bits.forEachIndexed { index, ch ->
            if (ch == '\u200C') id = id or (1 shl index)
        }
        if (id <= 0) return null
        val display = text.substring(0, start) + text.substring(end + MARK_END.length)
        return display to id
    }

    /** 去掉残留的编码标记（解码失败/系统截断时兜底，避免把零宽字符当正文发出去）。 */
    fun stripChoiceMarks(text: String): String =
        text.replace(MARK_START, "").replace(MARK_END, "")
            .filter { it != '\u200B' && it != '\u200C' }

    private val unicodeCounts: Map<String, Int> by lazy {
        unicode.values.groupingBy { it }.eachCount()
    }

    /** 同一个 Unicode 是否被多个 QQ 表情共用（多对一时不能反向猜名字）。 */
    fun isUniqueUnicode(name: String): Boolean {
        val emoji = unicode[name] ?: return false
        return (unicodeCounts[emoji] ?: 0) <= 1
    }

    fun normalize(raw: String): String =
        raw.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .removePrefix("/")
            .trim()

    /** 超级表情近似 Unicode → 名字（仅当该 emoji 唯一对应一个超级表情时才返回）。 */
    fun superNameForUnicode(emoji: String): String? {
        val key = emoji.trim()
        val matches = superUnicode.filterValues { it == key }.keys
        return matches.singleOrNull()
    }

    /** 普通小黄脸 Unicode → 名字（仅当该 emoji 唯一对应一个普通表情时才返回）。 */
    fun uniqueNameForUnicode(emoji: String): String? {
        val key = emoji.trim()
        val matches = unicode.filterValues { it == key }.keys
        return matches.singleOrNull()
    }

    /** 普通表情 → Unicode；没有映射返回 `[名字]`。 */
    fun display(raw: String): String {
        val name = normalize(raw)
        if (name.isBlank()) return "[表情]"
        // 组合文本优先于单 emoji；发送仍由 serverId/名字走真实表情。
        return composite[name] ?: unicode[name] ?: superUnicode[name] ?: "[$name]"
    }
}
