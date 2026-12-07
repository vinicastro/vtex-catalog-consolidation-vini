# Convenções Kotlin

Use nomes que revelem conteúdo e etapa, como `incomingOffers`, `normalizedProducts` e `identityDecisions`. Na aplicação, `productsFromDb` pode explicitar a origem. No domínio, prefira `catalogProducts` ou `catalogProductEvidence`. Quando `first` e `second` dificultarem a leitura, considere uma data class com propriedades nomeadas. Use extensões para transformações que se leem naturalmente como operações do tipo.

Controllers recebem dependências pelo construtor e retornam DTOs explícitos. A leitura estrutural do JSON valida os tipos antes de construir o DTO de entrada de cada ocorrência, preservando a rejeição parcial.

```kotlin
data class OfferInput(val name: String, val sellerName: String)
data class OfferResult(val recordIndex: Int, val status: ImportRecordStatus)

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

Nas orquestrações, ordene as etapas pelo fluxo de negócio. Dê nome às condições compostas quando isso esclarecer a decisão. Use argumentos nomeados quando a posição dos valores esconder seu significado. Reserve funções locais e `inline` para situações com benefício concreto.
