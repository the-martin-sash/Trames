// Trames CI: the few Android pieces the app's bridges touch, for a plain JVM.
package android.util
object Log {
    private fun p(l: String, t: String?, m: String?, e: Throwable? = null): Int { System.err.println("$l/$t: $m" + (e?.let { " ($it)" } ?: "")); return 0 }
    @JvmStatic fun v(t: String?, m: String?) = p("V", t, m)
    @JvmStatic fun d(t: String?, m: String?) = p("D", t, m)
    @JvmStatic fun i(t: String?, m: String?) = p("I", t, m)
    @JvmStatic fun w(t: String?, m: String?) = p("W", t, m)
    @JvmStatic fun w(t: String?, m: String?, e: Throwable?) = p("W", t, m, e)
    @JvmStatic fun e(t: String?, m: String?) = p("E", t, m)
    @JvmStatic fun e(t: String?, m: String?, e: Throwable?) = p("E", t, m, e)
}
object Base64 {
    const val NO_WRAP = 2
    @JvmStatic fun encodeToString(b: ByteArray, flags: Int): String = java.util.Base64.getEncoder().encodeToString(b)
}
