package com.example.scamcallmonitor.pilot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.settings.copyFor
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

internal fun inviteBitmap(code: String): Bitmap {
    val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 800, 800)
    val pixels = IntArray(matrix.width * matrix.height) {
        if (matrix[it % matrix.width, it / matrix.width]) Color.BLACK else Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

@Composable
internal fun KeepCheckVisible() {
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
}

@Composable
internal fun ShowInvite(code: String) {
    KeepCheckVisible()
    val t = LocalStrings.current::copyFor
    val context = LocalContext.current
    Text(t("Scan within 90 seconds. Only share privately with your caller. Anyone with this invitation on your network can join once.",
        "90 सेकंड में स्कैन करें। सिर्फ़ अपने साथी से निजी तौर पर साझा करें। नेटवर्क पर आमंत्रण पाने वाला कोई भी एक बार जुड़ सकता है।",
        "90 सेकंदांत स्कॅन करा. फक्त तुमच्या साथीला खाजगीत पाठवा. नेटवर्कवर आमंत्रण असलेले कोणीही एकदा जोडू शकते.",
        "90 seconds mein scan karein. Sirf apne caller ko privately bhejein. Network par invite wala koi bhi ek baar join kar sakta hai."))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(remember(code) { inviteBitmap(code).asImageBitmap() }, "QR", Modifier.widthIn(max = 320.dp).aspectRatio(1f))
    }
    TextButton(onClick = {
        if (PeerService.invitationCode.value == code)
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, code)
            }, null))
    }) { Text(t("Share private invitation", "निजी आमंत्रण भेजें", "खास आमंत्रण पाठवा", "Private invite bhejein")) }
}

@Composable
internal fun DirectJoin(granted: Boolean, token: String, setToken: (String) -> Unit) {
    val t = LocalStrings.current::copyFor
    val context = LocalContext.current
    var scan by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        scan = it
        denied = !it
    }
    if (granted && scan) {
        val view = remember {
            BarcodeView(context).apply {
                decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                decodeSingle {
                    scan = false
                    setToken(if (it.text.length in 100..1200 && it.text.startsWith("CS1:")) it.text else "?")
                }
            }
        }
        AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().height(248.dp))
        LifecycleResumeEffect(view) {
            view.resume()
            onPauseOrDispose { view.pause() }
        }
        OutlinedButton(onClick = { scan = false }) { Text(LocalStrings.current.close) }
        return
    }
    if (token.isBlank()) {
        Button(onClick = { if (PeerActivity.visible) PeerService.join(context, PhonePair()) },
            enabled = granted, modifier = Modifier.fillMaxWidth()) {
            Text(t("Create call", "कॉल बनाएँ", "कॉल सुरू करा", "Call banayein"))
        }
    }
    OutlinedButton(onClick = {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scan = true
        else camera.launch(Manifest.permission.CAMERA)
    }, enabled = granted, modifier = Modifier.fillMaxWidth()) {
        Text(t("Scan invitation QR", "आमंत्रण QR स्कैन करें", "आमंत्रण QR स्कॅन करा", "Invite QR scan karein"))
    }
    if (denied) Text(t("Camera off. Paste a private invitation below.", "कैमरा बंद है। नीचे आमंत्रण पेस्ट करें।",
        "कॅमेरा बंद आहे. खाली आमंत्रण पेस्ट करा.", "Camera off hai. Neeche invite paste karein."))
}
