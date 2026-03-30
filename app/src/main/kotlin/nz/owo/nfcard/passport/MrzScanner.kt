package nz.owo.nfcard.passport

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MrzAnalyzer(
    private val onMrzDetected: (MrzResult) -> Unit,
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var processing = false
    private var closed = false

    fun close() {
        closed = true
        recognizer.close()
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (processing || closed) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        processing = true
        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        recognizer.process(image)
            .addOnSuccessListener { result ->
                val fullText = result.text
                val mrz = MrzParser.parse(fullText)
                if (mrz != null) {
                    onMrzDetected(mrz)
                }
            }
            .addOnFailureListener { e ->
                Log.w("MrzAnalyzer", "OCR failed", e)
            }
            .addOnCompleteListener {
                processing = false
                imageProxy.close()
            }
    }
}
