"""Required service registrations for the packaged Android navigation apps."""


def verify_runtime_services(archive):
  required = {
    "META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory":
      "kotlinx.coroutines.android.AndroidDispatcherFactory",
    "META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler":
      "kotlinx.coroutines.android.AndroidExceptionPreHandler",
  }
  for name, implementation in required.items():
    try:
      content = archive.read(name).decode("utf-8")
    except KeyError as error:
      raise ValueError("APK runtime service registration missing: " + name) from error
    providers = {line.split("#", 1)[0].strip() for line in content.splitlines()}
    if implementation not in providers:
      raise ValueError("APK runtime service provider missing: " + implementation)
