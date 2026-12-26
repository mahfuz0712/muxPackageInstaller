package com.mux.packageinstaller

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import com.mux.packageinstaller.core.Assessment
import com.mux.packageinstaller.core.Phase
import com.mux.packageinstaller.core.Relation
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the HUD over white, the worst case for readability, into build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HudScreenshotTest {
    private val sample = ApkDetails(
        File("sample.apk"), "Example App", "com.example.application", "1.0.0", 1, null, 26, null, 35,
        26_004_684, null, Assessment(Relation.NEW, emptyList(), emptyList(), true),
        sha256 = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
        signerSha256 = "60303ae22b998861bce3b28f33eec1be758a213c86c93c076dbe9f558c11c752",
        signature = com.mux.packageinstaller.core.SignatureState.NOT_INSTALLED,
    )
    private val blocked = sample.copy(
        name = "A very long application name that cannot possibly fit",
        installedVersionName = "2.0.0",
        assessment = Assessment(
            Relation.DOWNGRADE, listOf("Older than the installed version. Uninstall it first."), emptyList(), true,
        ),
    )

    @Test fun render() {
        val states = mapOf(
            "ready" to UiState(Phase.READY, sample),
            "awaiting" to UiState(Phase.AWAITING_USER, sample, "Confirm in the Android dialog"),
            "blocked" to UiState(Phase.READY, blocked),
        )
        val out = File("build/screenshots").apply { mkdirs() }
        for ((name, state) in states) {
            for ((shape, w, h) in listOf(Triple("land", 960, 600), Triple("port", 420, 812))) {
                val view = InstallerHudView(RuntimeEnvironment.getApplication())
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, w, h)
                view.render(state)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).apply { drawColor(Color.WHITE); view.draw(this) }
                File(out, "$name-$shape.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
