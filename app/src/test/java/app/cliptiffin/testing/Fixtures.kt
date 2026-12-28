package app.cliptiffin.testing

/** The text of docs/testing/fixtures/[name]. */
fun fixture(name: String): String =
    checkNotNull(object {}.javaClass.getResource("/fixtures/$name")) { "No fixture $name" }.readText()
