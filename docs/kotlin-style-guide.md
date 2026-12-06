# Convenções Kotlin

Controllers recebem dependências pelo construtor e retornam DTOs explícitos. A leitura estrutural do JSON valida os tipos antes de construir o DTO de entrada de cada ocorrência, preservando a rejeição parcial.

```kotlin
data class OfferInput(val name: String, val sellerName: String)
data class OfferResult(val recordIndex: Int, val status: ImportStatus)

fun OfferInput.toProduct() = Product(name, null, null)

class ImportController(private val importCatalog: ImportCatalog)

@Bean
fun importCatalog(catalog: CatalogPort) = ImportCatalogService(catalog)
```

As extensões de conversão pertencem à fronteira que conhece os dois modelos. Separe enums de importação, resultados e evidências quando representarem responsabilidades próprias. Funções de domínio permanecem independentes do contexto Spring.

Prefira funções pequenas que expliquem uma etapa do negócio. Um comparador responde se as evidências confirmam identidade, conflito ou incerteza. A escolha de um representante pertence à decisão do lote.

```kotlin
@Test
fun preservesSellerSpellingOnReimport() {
    importOffer(sellerName = "MegaStore")
    importOffer(sellerName = " MEGASTORE ")
    assertEquals(listOf("MegaStore"), persistedSellerNames())
}
```

O exemplo ilustra o comportamento esperado. Os testes reais de persistência devem executar em SQLite temporário e conferir o estado confirmado por outra conexão.
