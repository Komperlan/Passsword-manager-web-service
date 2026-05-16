package passwordmanager

import cats.effect.Sync

import java.nio.file.Path
import scala.util.Try

final case class AppConfig(host: String, port: Int, storagePath: Path)

object AppConfig:
  private val HostEnv = "PASSWORD_MANAGER_HOST"
  private val PortEnv = "PASSWORD_MANAGER_PORT"
  private val StorageEnv = "PASSWORD_MANAGER_STORAGE"

  def load[F[_]: Sync]: F[AppConfig] =
    Sync[F].delay {
      val env = sys.env

      AppConfig(
        host = env.getOrElse(HostEnv, "0.0.0.0"),
        port = port(env),
        storagePath = Path.of(env.getOrElse(StorageEnv, "data/passwords.json"))
      )
    }

  private def port(env: Map[String, String]): Int =
    env.get(PortEnv) match
      case None => 8080
      case Some(value) =>
        Try(value.toInt).toOption.filter(port => port > 0 && port < 65536).getOrElse {
          throw IllegalArgumentException(s"$PortEnv must be a valid TCP port")
        }
