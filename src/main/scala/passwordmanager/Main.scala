package passwordmanager

import cats.effect.IO
import cats.effect.IOApp
import com.comcast.ip4s.Host
import com.comcast.ip4s.Port
import org.http4s.ember.server.EmberServerBuilder
import passwordmanager.http.PasswordRoutes
import passwordmanager.service.PasswordService
import passwordmanager.storage.FilePasswordRepository

object Main extends IOApp.Simple:
  def run: IO[Unit] =
    for
      config <- AppConfig.load[IO]
      repository <- FilePasswordRepository.create[IO](config.storagePath)
      service = new PasswordService[IO](repository)
      host = Host.fromString(config.host).getOrElse(Host.fromString("0.0.0.0").get)
      port = Port.fromInt(config.port).getOrElse(Port.fromInt(8080).get)
      app = PasswordRoutes.routes[IO](service).orNotFound
      _ <- EmberServerBuilder
        .default[IO]
        .withHost(host)
        .withPort(port)
        .withHttpApp(app)
        .build
        .use(_ => IO.println(s"Password manager is running at http://${host.toString}:$port") >> IO.never)
    yield ()
