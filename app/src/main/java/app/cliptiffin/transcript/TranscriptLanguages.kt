package app.cliptiffin.transcript

import java.util.Locale

/** What the owner can choose as "Preferred language". Groq refuses a code its model doesn't know, so only those are offered. */
object TranscriptLanguages {
    /** From the list of the Whisper model, without "jw", its own word for Javanese that nobody else uses. */
    private const val KNOWN =
        "en zh de es ru ko fr ja pt tr pl ca nl ar sv it id hi fi vi he uk el ms cs ro da hu ta no th ur hr bg lt la mi ml cy sk te fa lv bn sr az sl kn et mk br eu " +
            "is hy ne mn bs kk sq sw gl mr pa si km sn yo so af oc ka be tg sd gu am yi lo uz fo ht ps tk nn mt sa lb my bo tl mg as tt haw ln ha ba su yue"

    val codes: List<String> = KNOWN.split(" ")

    /** The languages of the phone first, in its order, and then all others by their name in [shownIn]. */
    fun offered(phone: List<String>, shownIn: Locale): List<String> {
        val own = phone.map(::usual).filter { it in codes }.distinct()
        return own + (codes - own.toSet()).sortedBy { nameOf(it, shownIn).lowercase(shownIn) }
    }

    /** "Bangla", as the phone says it. */
    fun nameOf(code: String, shownIn: Locale): String =
        Locale.forLanguageTag(code).getDisplayLanguage(shownIn).replaceFirstChar { it.titlecase(shownIn) }

    /** Java still uses three old codes, and Norwegian has two names. */
    private fun usual(code: String): String = when (code) {
        "iw" -> "he"
        "in" -> "id"
        "ji" -> "yi"
        "nb" -> "no"
        "fil" -> "tl"
        else -> code
    }
}
