// Reflection-based runner for the shim: runs every @Test method of the given classes, one fresh instance each.
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.lang.reflect.InvocationTargetException

fun main(args: Array<String>) {
    var passed = 0; var failed = 0
    val failures = mutableListOf<String>()
    for (name in args) {
        val cls = Class.forName(name)
        val tests = cls.methods.filter { it.isAnnotationPresent(Test::class.java) }.sortedBy { it.name }
        for (m in tests) {
            val inst = cls.getDeclaredConstructor().newInstance()
            val label = "${cls.simpleName}.${m.name}"
            try {
                cls.methods.filter { it.isAnnotationPresent(Before::class.java) }.forEach { it.invoke(inst) }
                try { m.invoke(inst) } finally {
                    cls.methods.filter { it.isAnnotationPresent(After::class.java) }.forEach { it.invoke(inst) }
                }
                passed++; println("PASS  $label")
            } catch (e: InvocationTargetException) {
                failed++; val c = e.targetException
                println("FAIL  $label  -> ${c.javaClass.simpleName}: ${c.message}"); failures += label
                c.printStackTrace(System.out)
            } catch (e: Throwable) {
                failed++; println("FAIL  $label  -> ${e.javaClass.simpleName}: ${e.message}"); failures += label
            }
        }
    }
    println("\nRESULT: passed=$passed failed=$failed total=${passed + failed}")
    if (failed > 0) { println("FAILED: $failures"); System.exit(1) }
}
