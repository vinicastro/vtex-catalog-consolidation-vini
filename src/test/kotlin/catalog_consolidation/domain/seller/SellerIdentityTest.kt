package catalog_consolidation.domain.seller

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class SellerIdentityTest {
    @Test
    fun foldsCaseAndTrimsOuterSpacesOnly() {
        assertEquals("ilha á  sul", "  ILHA Á  SUL  ".toSellerKey())
        assertNotEquals("Á".toSellerKey(), "A".toSellerKey())
        assertNotEquals("A  B".toSellerKey(), "A B".toSellerKey())
        assertNotEquals("A-B".toSellerKey(), "A B".toSellerKey())
        assertNotEquals("\tLoja".toSellerKey(), "Loja".toSellerKey())
    }

    @Test
    fun rejectsMissingCommercialName() {
        assertFailsWith<IllegalArgumentException> { "   ".toSellerKey() }
    }
}
