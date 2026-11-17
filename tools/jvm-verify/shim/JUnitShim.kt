// Minimal JUnit-4-API-compatible shim used ONLY by tools/jvm-verify/run.sh in environments that cannot reach
// Maven Central (e.g. the authoring sandbox). The real Gradle build uses org.junit:junit:4.13.2. Tests are
// written against the common subset of the API so they compile and behave identically under both.
package org.junit

@Retention(AnnotationRetention.RUNTIME) @Target(AnnotationTarget.FUNCTION) annotation class Test
@Retention(AnnotationRetention.RUNTIME) @Target(AnnotationTarget.FUNCTION) annotation class Before
@Retention(AnnotationRetention.RUNTIME) @Target(AnnotationTarget.FUNCTION) annotation class After

class AssertionError2(message: String) : AssertionError(message)

object Assert {
    fun interface ThrowingRunnable { @Throws(Throwable::class) fun run() }

    @JvmStatic fun fail(message: String? = null): Nothing = throw AssertionError(message ?: "fail")
    @JvmStatic fun assertTrue(condition: Boolean) { if (!condition) fail("expected true") }
    @JvmStatic fun assertTrue(message: String, condition: Boolean) { if (!condition) fail(message) }
    @JvmStatic fun assertFalse(condition: Boolean) { if (condition) fail("expected false") }
    @JvmStatic fun assertFalse(message: String, condition: Boolean) { if (condition) fail(message) }
    @JvmStatic fun assertNull(o: Any?) { if (o != null) fail("expected null") }
    @JvmStatic fun assertNotNull(o: Any?) { if (o == null) fail("expected not null") }
    @JvmStatic fun assertEquals(expected: Any?, actual: Any?) { if (expected != actual) fail("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(expected: Long, actual: Long) { if (expected != actual) fail("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(message: String, expected: Any?, actual: Any?) { if (expected != actual) fail("$message: expected <$expected> but was <$actual>") }
    @JvmStatic fun assertNotEquals(unexpected: Any?, actual: Any?) { if (unexpected == actual) fail("values should differ: <$actual>") }
    @JvmStatic fun assertSame(expected: Any?, actual: Any?) { if (expected !== actual) fail("not same") }
    @JvmStatic fun assertArrayEquals(expected: ByteArray?, actual: ByteArray?) {
        if (!java.util.Arrays.equals(expected, actual)) fail("byte arrays differ")
    }
    @JvmStatic fun <T : Throwable> assertThrows(expected: Class<T>, runnable: ThrowingRunnable): T {
        try { runnable.run() } catch (t: Throwable) {
            if (expected.isInstance(t)) return expected.cast(t)!!
            throw AssertionError("expected ${expected.simpleName} but got ${t.javaClass.name}", t)
        }
        throw AssertionError("expected ${expected.simpleName} to be thrown, but nothing was thrown")
    }
}
