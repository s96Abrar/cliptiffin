package app.cliptiffin.engine

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import org.junit.Assert.assertThrows
import org.junit.Test

class EngineProgramTest {

    @Test
    fun `TC-ENG-10 a library that cannot be loaded is a failed start, not the end of the app`() {
        val broken = ExceptionInInitializerError(IllegalStateException("not a concrete class"))
        val failure = assertThrows(EngineFailure::class.java) { translated(started = true) { throw broken } }
        assertThat(failure.started).isFalse()
        assertThat(failure.output).contains("not a concrete class")
        assertThrows(EngineFailure::class.java) { translated(started = false) { throw UnsatisfiedLinkError("libpython.so") } }
    }

    @Test
    fun `an exception keeps its words, and being stopped stays being stopped`() {
        assertThat(assertThrows(EngineFailure::class.java) { translated(started = true) { throw IOException("no room") } }.output).isEqualTo("no room")
        assertThrows(InterruptedException::class.java) { translated(started = true) { throw InterruptedException() } }
    }
}
