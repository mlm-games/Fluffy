package app.fluffy.archive

import net.lingala.zip4j.exception.ZipException
import org.apache.commons.compress.PasswordRequiredException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tukaani.xz.CorruptedInputException
import java.io.IOException

class PasswordAuthFailureTest {

    @Test
    fun passwordRequiredWithSuppliedPasswordIsAuthFailure() {
        assertTrue(passwordAuthFailure(PasswordRequiredException("x"), passwordSupplied = true))
    }

    @Test
    fun passwordRequiredWithoutSuppliedPasswordIsNotAuthFailure() {
        assertFalse(passwordAuthFailure(PasswordRequiredException("x"), passwordSupplied = false))
    }

    @Test
    fun corruptInputWithSuppliedPasswordIsAuthFailure() {
        assertTrue(passwordAuthFailure(CorruptedInputException("Compressed data is corrupt"), passwordSupplied = true))
    }

    @Test
    fun corruptInputWithoutSuppliedPasswordIsNotAuthFailure() {
        assertFalse(passwordAuthFailure(CorruptedInputException("Compressed data is corrupt"), passwordSupplied = false))
    }

    @Test
    fun zipWrongPasswordTypeIsAuthFailure() {
        assertTrue(
            passwordAuthFailure(
                ZipException("Wrong password", ZipException.Type.WRONG_PASSWORD),
                passwordSupplied = true
            )
        )
    }

    @Test
    fun unrelatedErrorIsNotAuthFailure() {
        assertFalse(passwordAuthFailure(IOException("disk full"), passwordSupplied = true))
    }
}
