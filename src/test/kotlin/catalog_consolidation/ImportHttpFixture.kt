package catalog_consolidation

import org.junit.jupiter.api.io.TempDir
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.sql.DriverManager
import javax.sql.DataSource

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class ImportHttpFixture(
    dataSource: DataSource,
) {
    protected val database = JdbcTemplate(dataSource)
    protected val json = JsonMapper.builder().build()
    private val client = HttpClient.newHttpClient()

    @LocalServerPort
    private var port = 0

    protected fun post(
        body: String,
        contentType: String = "application/json",
        path: String = "/imports",
    ): HttpResponse<String> {
        val request =
            HttpRequest
                .newBuilder(URI("http://127.0.0.1:$port$path"))
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
        return client.send(request, HttpResponse.BodyHandlers.ofString())
    }

    protected fun get(path: String): HttpResponse<String> =
        client.send(HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).GET().build(), HttpResponse.BodyHandlers.ofString())

    protected fun offer(
        name: String,
        seller: String,
        id: String,
    ) = mapOf("Name" to name, "SellerName" to seller, "Id" to id, "Brand" to "Aurora", "Category" to "Celulares")

    companion object {
        @TempDir
        @JvmStatic
        lateinit var directory: Path

        @DynamicPropertySource
        @JvmStatic
        fun database(properties: DynamicPropertyRegistry) {
            val path = directory.resolve("catalog.db")
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                ResourceDatabasePopulator(ClassPathResource("catalog/legacy.sql")).populate(it)
            }
            properties.add("catalog.db-path") { path.toString() }
        }
    }
}
