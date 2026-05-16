package passwordmanager.http

import java.nio.charset.StandardCharsets

object OpenApi:
  val yaml: String = resource("openapi.yaml")
  val swaggerUi: String = resource("swagger-ui.html")

  private def resource(name: String): String =
    val stream = Option(Thread.currentThread().getContextClassLoader.getResourceAsStream(name))
      .getOrElse(throw IllegalStateException(s"Resource $name was not found"))

    try String(stream.readAllBytes(), StandardCharsets.UTF_8)
    finally stream.close()
