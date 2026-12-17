package app.pushduel

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import app.pushduel.databinding.FragmentTrainBinding
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import java.util.concurrent.Executors

class TrainFragment : Fragment() {

    private var _b: FragmentTrainBinding? = null
    private val b get() = _b!!
    private val poseDetector by lazy {
        PoseDetection.getClient(
            com.google.mlkit.vision.pose.defaults.PoseDetectorOptions.Builder()
                .setDetectorMode(com.google.mlkit.vision.pose.defaults.PoseDetectorOptions.STREAM_MODE)
                .build()
        )
    }
    private val detector = PushUpDetector()
    private val analyzerExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else b.hintText.text = "Нужен доступ к камере, чтобы считать отжимания"
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentTrainBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        updateCounts()
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(requireContext())
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(b.preview.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(analyzerExecutor, PoseAnalyzer()) }
                provider.unbindAll()
                provider.bindToLifecycle(viewLifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (e: Exception) {
                b.hintText.text = "Ошибка камеры: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private inner class PoseAnalyzer : ImageAnalysis.Analyzer {
        override fun analyze(imageProxy: androidx.camera.core.ImageProxy) {
            val mediaImage = imageProxy.image
            if (mediaImage == null) {
                imageProxy.close()
                return
            }
            val rotation = imageProxy.imageInfo.rotationDegrees
            val image = InputImage.fromMediaImage(mediaImage, rotation)
            poseDetector.process(image)
                .addOnSuccessListener { pose -> onPose(pose, imageProxy.width, imageProxy.height, rotation) }
                .addOnFailureListener { }
                .addOnCompleteListener { imageProxy.close() }
        }
    }

    private fun onPose(pose: Pose, w: Int, h: Int, rotation: Int) {
        val lmk = { type: Int -> pose.getPoseLandmark(type) }
        val ls = lmk(PoseLandmark.LEFT_SHOULDER) ?: return
        val rs = lmk(PoseLandmark.RIGHT_SHOULDER) ?: return
        val le = lmk(PoseLandmark.LEFT_ELBOW) ?: return
        val re = lmk(PoseLandmark.RIGHT_ELBOW) ?: return
        val lh = lmk(PoseLandmark.LEFT_HIP)
        val rh = lmk(PoseLandmark.RIGHT_HIP)
        val lw = lmk(PoseLandmark.LEFT_WRIST)
        val rw = lmk(PoseLandmark.RIGHT_WRIST)

        val upright = rotation == 90 || rotation == 270
        val frameW = if (upright) h.toFloat() else w.toFloat()
        val frameH = if (upright) w.toFloat() else h.toFloat()

        fun f(l: PoseLandmark?) = if (l != null)
            PushUpDetector.Landmark(l.position.x, l.position.y, l.inFrameLikelihood)
        else
            PushUpDetector.Landmark(0f, 0f, 0f)

        val frame = PushUpDetector.Frame(f(ls), f(rs), f(le), f(re), f(lw), f(rw), f(lh), f(rh), frameW, frameH)
        val counted = detector.onFrame(frame)

        val fakeHip = PushUpDetector.Landmark(
            (ls.position.x + rs.position.x) / 2f,
            (ls.position.y + rs.position.y) / 2f + 1f,
            0f
        )
        val hip = if (lh != null && rh != null) {
            PushUpDetector.Landmark((lh.position.x + rh.position.x) / 2f, (lh.position.y + rh.position.y) / 2f, minOf(lh.inFrameLikelihood, rh.inFrameLikelihood))
        } else fakeHip

        if (counted) {
            val total = ScoreStore.addPushUp(requireContext())
            postUi {
                updateCounts()
                Toast.makeText(requireContext(), "+1 Отжимание!", Toast.LENGTH_SHORT).show()
            }
        }
        postUi { renderOverlay(frame, hip, frameH, lw, rw) }
    }

    private fun renderOverlay(
        frame: PushUpDetector.Frame,
        hip: PushUpDetector.Landmark,
        frameH: Float,
        lw: PoseLandmark?,
        rw: PoseLandmark?
    ) {
        val pts = listOf(
            frame.leftShoulder, frame.rightShoulder, frame.leftElbow, frame.rightElbow, hip
        ).map { it.x to it.y } +
            listOfNotNull(lw, rw).map { it.position.x to it.position.y }

        val bones = listOf(
            frame.leftShoulder to frame.rightShoulder,
            frame.leftShoulder to frame.leftElbow,
            frame.rightShoulder to frame.rightElbow,
            frame.leftShoulder to hip,
            frame.rightShoulder to hip
        ).map { (it.first.x to it.first.y) to (it.second.x to it.second.y) }

        val zoneTop = if (detector.pxPerCm > 0)
            (frameH - (PushUpDetector.DEFAULT_DOWN_DEPTH_CM * detector.pxPerCm)).toFloat()
        else -1f

        val label = when (detector.phase) {
            PushUpDetector.Phase.CALIBRATING -> "Встань в план — калибровка…"
            PushUpDetector.Phase.UP -> if (detector.lastDepthCm != Double.MAX_VALUE)
                "Опустись: грудь до ${PushUpDetector.DEFAULT_DOWN_DEPTH_CM.toInt()} см от пола (сейчас %.0f см)".format(detector.lastDepthCm)
            else "Опустись вниз"
            PushUpDetector.Phase.DOWN -> "Теперь поднимись!"
        }

        b.overlay.update(pts, bones, zoneTop, label)
        b.hintText.text = label
    }

    private fun updateCounts() {
        b.countText.text = detector.reps.toString()
        b.todayText.text = "Сегодня всего: ${ScoreStore.currentToday(requireContext())}"
    }

    private fun postUi(block: () -> Unit) {
        val v = view ?: return
        v.post(block)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cameraProvider?.unbindAll()
        analyzerExecutor.shutdown()
        poseDetector.close()
        _b = null
    }
}
