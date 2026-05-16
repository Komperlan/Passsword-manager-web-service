ThisBuild / scalaVersion := "3.3.5"
ThisBuild / organization := "ru.passwordmanager"

lazy val root = (project in file("."))
  .settings(
    name := "password-manager-web-service",
    Compile / run / fork := true,
    Compile / mainClass := Some("passwordmanager.Main"),
    assembly / mainClass := Some("passwordmanager.Main"),
    assembly / assemblyJarName := "password-manager.jar",
    assembly / assemblyMergeStrategy := {
      case PathList("META-INF", "services", _*) => MergeStrategy.concat
      case PathList("META-INF", _*)             => MergeStrategy.discard
      case path                                 => (assembly / assemblyMergeStrategy).value(path)
    },
    libraryDependencies ++= Seq(
      "org.typelevel" %% "cats-effect" % "3.7.0",
      "org.http4s" %% "http4s-ember-server" % "0.23.34",
      "org.http4s" %% "http4s-dsl" % "0.23.34",
      "org.http4s" %% "http4s-circe" % "0.23.34",
      "io.circe" %% "circe-generic" % "0.14.15",
      "io.circe" %% "circe-parser" % "0.14.15",
      "ch.qos.logback" % "logback-classic" % "1.5.32" % Runtime,
      "org.typelevel" %% "munit-cats-effect" % "2.2.0" % Test
    )
  )
