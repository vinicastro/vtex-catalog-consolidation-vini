package catalog_consolidation.adapter.configuration

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class CatalogPathIT {
    @TempDir
    lateinit var directory: Path

    @Test
    fun missingDatabaseIsNotCreated() {
        val missing = directory.resolve("missing.db")
        assertFailsWith<IllegalArgumentException> { CatalogConfiguration().catalogDataSource(missing.toString(), 100) }
        assertFalse(Files.exists(missing))
    }

    @Test
    fun rejectsReferenceBeforeOpeningDatabase() {
        val reference = Files.createDirectories(directory.resolve("data/reference")).resolve("catalog.db")
        val contents = byteArrayOf(1, 2, 3)
        Files.write(reference, contents)
        assertFailsWith<IllegalArgumentException> { CatalogConfiguration().catalogDataSource(reference.toString(), 100) }
        assertContentEquals(contents, Files.readAllBytes(reference))
    }
}
