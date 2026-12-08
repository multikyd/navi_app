import io
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

from apk_runtime import verify_runtime_services
from restore_apk_metadata import restore, signature


class TestRuntimeMetadata(unittest.TestCase):
  def test_signatures_only_are_removed(self):
    self.assertTrue(signature("META-INF/CERT.RSA"))
    self.assertTrue(signature("META-INF/MANIFEST.MF"))
    self.assertFalse(signature("META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory"))
    self.assertFalse(signature("META-INF/kotlinx_coroutines_core.version"))

  def test_missing_main_dispatcher_is_rejected(self):
    with ZipFile(io.BytesIO(), "w") as archive:
      with self.assertRaisesRegex(ValueError, "runtime service registration missing"):
        verify_runtime_services(archive)

  def test_restoration_keeps_code_and_restores_service_providers(self):
    with tempfile.TemporaryDirectory() as folder:
      current, reference, output = [Path(folder)/name for name in ("input.apk", "reference.apk", "output.apk")]
      with ZipFile(current, "w") as archive:
        archive.writestr("classes.dex", b"new signal panel")
        archive.writestr("META-INF/CERT.RSA", b"obsolete signature")
      with ZipFile(reference, "w") as archive:
        archive.writestr("classes.dex", b"old signal panel")
        archive.writestr("META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory",
                         "kotlinx.coroutines.android.AndroidDispatcherFactory\n")
        archive.writestr("META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler",
                         "kotlinx.coroutines.android.AndroidExceptionPreHandler\n")
        archive.writestr("META-INF/CERT.RSA", b"previous signature")
      self.assertEqual(restore(current, reference, output), 2)
      with ZipFile(output) as archive:
        verify_runtime_services(archive)
        self.assertEqual(archive.read("classes.dex"), b"new signal panel")
        self.assertNotIn("META-INF/CERT.RSA", archive.namelist())
