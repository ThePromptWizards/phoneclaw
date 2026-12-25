package com.example.universal

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/**
 * Turns an everyday command into a script on the phone itself: at once, offline and without AI.
 *
 * Returns null when the words ask for anything more than one simple thing. That is the AI's job.
 */
internal fun simpleScript(heard: String, apps: () -> Collection<String>, now: Calendar = Calendar.getInstance()): String? {
    val words = plain(heard)
    fun said(pattern: String) = Regex(pattern).matchEntire(words)?.groupValues?.drop(1)?.filter { it.isNotEmpty() }

    // "every 10 minutes open YouTube", "open YouTube every day at 8"
    Regex("\\bevery (?:(\\d+|[a-z]+) )?(second|minute|hour|day|morning|evening|night)s?\\b").find(words)?.let { every ->
        val count = every.groupValues[1].let { if (it.isEmpty()) 1 else number(it) } ?: return null
        val unit = every.groupValues[2]
        val before = words.substring(0, every.range.first)
        var after = words.substring(every.range.last + 1).trim()
        val times = when (unit) {
            "second" -> "*/$count * * * *"
            "minute" -> "0 */$count * * *"
            "hour" -> "0 0 */$count * *"
            else -> {
                val at = after.removePrefix("at ").split(' ')
                val (length, time) = (minOf(4, at.size) downTo 1).firstNotNullOfOrNull { n ->
                    clock(at.take(n).joinToString(" ") + when (unit) { "morning" -> " in the morning"; "day" -> ""; else -> " in the evening" }, now)?.let { n to it }
                }?.takeIf { after.startsWith("at ") && count == 1 } ?: return null
                after = at.drop(length).joinToString(" ")
                "0 ${time.second} ${time.first} * *"
            }
        }
        if (before.isNotBlank() && after.isNotBlank()) return null
        val task = (before + after).trim().removePrefix("to ")
        // Something like "until noon" or "on Mondays" is left over, which only the AI can work out.
        if (task.isEmpty() || Regex("^(?:at|on|from|until|between|except|starting) |\\bat \\d").containsMatchIn(task)) return null
        return "schedule(${quoted(task)}, ${quoted(times)});"
    }
    said("(?:clear|cancel|delete|remove|stop) (?:all |the |my |all my |all the )?(?:schedule|scheduled tasks|tasks)")
        ?.let { return "clearSchedule();" }

    val light = "(?:the |my )?(?:flash ?light|torch|flash)"
    said("(?:turn|switch|put) on $light|(?:turn |switch |put )?$light on|flash ?light|torch")?.let { return "toggleFlashlight(true);" }
    said("(?:turn|switch|put) off $light|(?:turn |switch |put )?$light off")?.let { return "toggleFlashlight(false);" }

    val make = "(?:(?:set|start|create|make|put on|give me) )?(?:me )?(?:a |an |the |my )?"
    (said("${make}timer (?:for |of |to )?(.+)") ?: said("$make(.+?) timer") ?: said("wake me(?: up)? in (.+)"))
        ?.let { (length) -> seconds(length)?.let { return if (it % 60 == 0) "setTimer(${it / 60});" else "setTimer($it / 60);" } }
    said("${make}alarm (?:for |at |to )?(.+)")?.let { (time) -> clock(time, now)?.let { (h, m) -> return "setAlarm($h, $m, \"\");" } }
    said("wake me(?: up)? (?:at |by )?(.+)")?.let { (time) ->
        clock("$time in the morning", now)?.let { (h, m) -> return "setAlarm($h, $m, \"\");" }
    }

    val ask = "(?:what's |what is |how's |how is |check |tell me |show me |get )?(?:the |my )?"
    (said("$ask(?:phone's )?battery(?: level| life| percentage| percent| status)?(?: at| left| like)?")
        ?: said("how much (?:battery|charge|power)(?: life)?(?: do i have| is there| is| have i got)?(?: left)?"))
        ?.let { return "speakText(\"Battery is at \" + getBatteryLevel() + \" percent\");" }
    said("${ask}(?:current )?time(?: is it)?(?: now)?|what time is it(?: now)?")?.let { return "speakText(\"It is \" + getCurrentTime());" }
    said("$ask(?:today's |current )?date(?: today| is it)?|what day is it(?: today)?|what's today|what is today")
        ?.let { return "speakText(\"It is \" + getCurrentDate());" }

    val set = "(?:(?:set|turn|change|put) )?(?:the |my )?"
    said("$set(?:(music|media|ringer|ring|ringtone|alarm) )?volume (?:up |down )?(?:to |at )?(\\d{1,3}) ?(?:%|percent)?")?.let {
        val kind = when (it.first()) { "ringer", "ring", "ringtone" -> "ringer"; "alarm" -> "alarm"; else -> "media" }
        return "setVolume(\"$kind\", ${it.last().toInt().coerceAtMost(100)});"
    }
    said("(?:full|max|maximum) volume|${set}volume (?:to |all the way )?(?:full|max|maximum|up all the way)")?.let { return "setVolume(\"media\", 100);" }
    val sound = "(?:the |my )?(?:volume|sound|music|it)"
    said("turn up $sound|turn $sound up|(?:the )?volume up|louder|make it louder")?.let { return "volumeUp();" }
    said("turn down $sound|turn $sound down|(?:the )?volume down|quieter|make it quieter")?.let { return "volumeDown();" }
    said("(?:mute|silence)(?: the| my)?(?: phone| sound| volume| music| media)?")?.let { return "setVolume(\"media\", 0);" }
    said("unmute(?: the| my)?(?: phone| sound| volume| music| media)?")?.let { return "setVolume(\"media\", 50);" }
    said("$set(?:screen )?brightness (?:up |down )?(?:to |at )?(\\d{1,3}) ?(?:%|percent)?")?.let { (level) ->
        return "setBrightness(${level.toInt().coerceAtMost(100)});"
    }
    said("(?:full|max|maximum) brightness|$set(?:screen )?brightness (?:to |all the way )?(?:full|max|maximum|up)")?.let { return "setBrightness(100);" }

    val switches = mapOf("wifi" to "toggleWiFi", "bluetooth" to "toggleBluetooth", "do not disturb" to "toggleDoNotDisturb",
        "airplane mode" to "toggleAirplaneMode", "auto rotate" to "toggleAutoRotate")
    val switch = "(?:the |my )?(${switches.keys.joinToString("|")})"
    said("(?:turn|switch|put) (on|off) $switch|(enable|disable) $switch")?.let { (way, what) ->
        return "${switches[what]}(${way == "on" || way == "enable"});"
    }
    said("(?:turn|switch|put) $switch (on|off)")?.let { (what, way) -> return "${switches[what]}(${way == "on"});" }
    said("(?:open|show|show me|go to) (?:the |my )?(wifi|bluetooth|location|battery|display|sound|storage|privacy|security) settings")
        ?.let { (page) -> return "open${if (page == "wifi") "WiFi" else page.replaceFirstChar { it.uppercase() }}Settings();" }

    said("(?:call|dial|ring|phone)(?: the number)? (\\+?[\\d ()-]{3,})")?.let { (number) ->
        return "makePhoneCall(${quoted(number.filter { it.isDigit() || it == '+' })});"
    }

    said("(?:go |take me )?home|(?:go to |show me )?(?:the |my )?home ?screen|press home")?.let { return "pressHome();" }
    said("(?:go |press )?back")?.let { return "pressBack();" }
    said("(?:show |show me |open )?(?:the |my )?recent apps|switch apps")?.let { return "openRecentApps();" }
    said("(?:show |show me |open |check |pull down )?(?:the |my )?notifications?")?.let { return "openNotifications();" }
    said("lock (?:the |my )?(?:phone|screen)|lock it")?.let { return "lockScreen();" }
    said("(?:take |grab )?(?:a )?screen ?shot")?.let { return "takeScreenshot();" }
    said("(?:take|snap) (?:a |me a )?(?:photo|picture|pic|selfie)")?.let { return "openCamera();" }

    said("pause(?: the| my)?(?: music| song| video| it| playback)?|stop (?:the |my )?(?:music|song|video|playback)")?.let { return "pauseMusic();" }
    said("(?:play|resume|unpause)(?: the| my| some)?(?: music| song| playback| it)?")?.let { return "playMusic();" }
    said("(?:next|skip)(?: the| this)?(?: song| track| one)?|(?:play |go to )(?:the )?next (?:song|track)")?.let { return "nextTrack();" }
    said("(?:play |go to )?(?:the )?(?:previous|last) (?:song|track)")?.let { return "previousTrack();" }

    // One step only: "search for flights and book one" is not a search.
    if (Regex("\\b(?:and|then) (?:open|tap|click|press|send|tell|text|call|message|play|book|buy|order|add|save|share|copy|post|scroll|read|write|type|reply|go|turn|set|search|find|show)\\b").containsMatchIn(words)) return null

    (said("(?:search|look on|look in) youtube for (.+)") ?: said("(?:search for|search|look for|look up|find|play|watch|put on|show me) (.+) on youtube"))
        ?.let { (what) -> return "speakText(${quoted("Here is $what on YouTube")});\nopenWebsite(${quoted("https://www.youtube.com/results?search_query=${encoded(what)}")});" }
    said("(?:play|put on) (.+) on (spotify|youtube music)")?.let { (what, where) -> return "playSong(${quoted(what)}, ${quoted(where)});" }
    said("(?:google|search google for|search the (?:web|internet) for|search online for|search up|look up|search for) (.+)")
        ?.let { (what) -> return "searchWeb(${quoted(what)});" }

    said("(?:$opening|go to|take me to|switch to|show me|load) (?:the |my )?(.+?)(?: app| application)?")
        ?.let { (name) -> appNamed(name, apps())?.let { return "speakText(${quoted("Opening $it")});\nopenApp(${quoted(it)});" } }

    said("(?:navigate|take me|drive me|drive|get me|guide me|(?:get |give me |show me )?(?:the )?directions|how do i get) to (.+)")
        ?.let { (place) -> return "navigateToAddress(${quoted(place)});" }
    (said("(?:find |show me |where's |where is |what's )(?:the |a )?(?:nearest|closest) (.+)")
        ?: said("(?:find |show me |search for |are there any |is there an? )?(?:the |some |a )?(.+) (?:near me|nearby|around here)"))
        ?.let { (what) -> return "searchNearby(${quoted(what)});" }
    return null
}

private const val opening = "(?:open|launch|start|run|pull up|bring up)(?: up)?"

/** The name in a plain "open Netflix", or null when the words ask for more than that. */
internal fun appToOpen(heard: String): String? =
    Regex("$opening (?:the |my )?(\\S+(?: \\S+){0,2}?)(?: app| application)?").matchEntire(plain(heard))?.groupValues?.get(1)
        ?.takeIf { !Regex("\\b(?:and|then|to|for|in|on)\\b").containsMatchIn(it) }

/** The installed app that [words] name, however the phone wrote them down: "tik tok" is TikTok. */
internal fun appNamed(words: String, apps: Collection<String>): String? {
    fun squash(text: String) = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    fun find(name: String) = apps.firstOrNull { squash(it) == name }
        ?: apps.filter { name.length >= 3 && name in squash(it) }.minByOrNull { it.length }
    val wanted = squash(words)
    if (wanted.isEmpty()) return null
    return find(wanted) ?: otherNames[wanted]?.firstNotNullOfOrNull { find(it) }
}

private val otherNames = mapOf(
    "twitter" to listOf("x"), "fb" to listOf("facebook"), "email" to listOf("gmail", "outlook"), "emails" to listOf("gmail", "outlook"),
    "browser" to listOf("chrome", "internet", "firefox"), "internet" to listOf("chrome", "firefox"), "web" to listOf("chrome", "internet"),
    "texts" to listOf("messages"), "textmessages" to listOf("messages"), "sms" to listOf("messages"), "gallery" to listOf("photos"),
    "photos" to listOf("gallery"), "pictures" to listOf("gallery", "photos"), "appstore" to listOf("playstore"), "notes" to listOf("keep"),
    "alarm" to listOf("clock"), "alarms" to listOf("clock"), "files" to listOf("myfiles"), "dialer" to listOf("phone")
)

private fun plain(heard: String): String {
    var words = heard.lowercase(Locale.ROOT).replace('’', '\'').replace(Regex("[\"“”]"), "")
        .replace(Regex("[.!?,;:]+(?=\\s|$)"), "").replace(Regex("\\bwi-?\\s?fi\\b"), "wifi")
        .replace(Regex("\\bauto-?\\s?rotat(?:e|ion)\\b"), "auto rotate").replace(Regex("\\s+"), " ").trim()
    val before = Regex("^(?:hey |ok |okay |hi )?phone ?claw |^(?:hey|ok|okay|please|just|now|can you|could you|would you|will you|i want you to|i want to|i'd like to|i need to|i need you to|go ahead and) ")
    val after = Regex(" (?:please|for me|right now|now|thanks|thank you)$")
    while (true) {
        val less = words.replace(before, "").replace(after, "")
        if (less == words) return words
        words = less
    }
}

private val numbers = ("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen " +
    "eighteen nineteen twenty").split(" ").withIndex().associate { (n, word) -> word to n } +
    mapOf("a" to 1, "an" to 1, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "ninety" to 90)

/** "45", "forty five" or "forty-five". */
private fun number(words: String): Int? {
    words.toIntOrNull()?.let { return it }
    val parts = words.split(' ', '-').map { numbers[it] ?: return null }
    return when {
        parts.size == 1 -> parts[0]
        parts.size == 2 && parts[0] in 20..90 && parts[1] in 1..9 -> parts[0] + parts[1]
        else -> null
    }
}

/** "5 minutes", "an hour and a half", "1 hour 30 minutes" or "half an hour", in seconds. */
private fun seconds(length: String): Int? {
    val whole = length.replace("half an hour", "30 minutes").replace("half a minute", "30 seconds")
        .replace(Regex("(.+?) and a half (hour|minute)s?"), "$1 $2 and a half")
        .replace(Regex("hours? and a half"), "hour 30 minutes").replace(Regex("minutes? and a half"), "minute 30 seconds")
    var total = 0
    var rest = whole
    val part = Regex("^(?:and )?([a-z0-9 -]+?)[ -](hour|hr|minute|min|second|sec)s?(?: |$)")
    while (rest.isNotEmpty()) {
        val found = part.find(rest) ?: return null
        val count = number(found.groupValues[1]) ?: return null
        total += count * when (found.groupValues[2][0]) { 'h' -> 3600; 'm' -> 60; else -> 1 }
        rest = rest.substring(found.range.last + 1).trim()
    }
    return total.takeIf { it in 1..86_400 }
}

/** The hour and minute meant by "7", "7:30 pm", "19:00", "noon" or "7 tomorrow". */
private fun clock(time: String, now: Calendar): Pair<Int, Int>? {
    var rest = " $time "
    fun has(pattern: String): Boolean { val r = Regex(" (?:$pattern)(?= )"); return r.containsMatchIn(rest).also { rest = rest.replace(r, "") } }
    val evening = has("(?:in the|this) evening|at night|tonight|in the afternoon|this afternoon")
    val morning = has("tomorrow morning|in the morning|this morning") || has("tomorrow|for tomorrow")
    has("today|o'clock|sharp")
    val said = rest.trim()
    if (said == "noon" || said == "midday") return 12 to 0
    if (said == "midnight") return 0 to 0
    val parts = Regex("([a-z]+|\\d{1,2})(?:(?:[:. ])(\\d{2}|[a-z]+(?:[ -][a-z]+)?))?(?: ?([ap])\\.? ?m\\.?)?").matchEntire(said)?.groupValues ?: return null
    val hour = number(parts[1])?.takeIf { it in 0..23 } ?: return null
    val minute = if (parts[2].isEmpty()) 0 else number(parts[2])?.takeIf { it in 0..59 } ?: return null
    if (hour > 12 || hour == 0) return hour to minute
    val am = hour % 12
    return when {
        parts[3] == "a" -> am
        parts[3] == "p" || evening -> am + 12
        morning -> am
        // No morning or evening was said, so it is whichever comes next.
        else -> listOf(am, am + 12).minBy { h -> Math.floorMod((h * 60 + minute) - (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) - 1, 1440) }
    } to minute
}

private fun quoted(text: String): String = JSONObject.quote(text)
private fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8")
