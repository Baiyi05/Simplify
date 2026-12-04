package com.simplify.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.widget.SimplifyWidgets
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Older launchers ignore previewLayout: every provider needs its own real PNG. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class WidgetPreviewCompatibilityTest {
    @Test fun everyManifestProviderHasTheMatchingFallbackImageAndScalableLayout() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val namespace = "http://schemas.android.com/apk/res/android"
        SimplifyWidgets.catalog.forEach { spec ->
            @Suppress("DEPRECATION")
            val receiver = context.packageManager.getReceiverInfo(ComponentName(context, spec.provider), PackageManager.GET_META_DATA)
            receiver.loadXmlMetaData(context.packageManager, "android.appwidget.provider").use { xml ->
                while (xml.next() != org.xmlpull.v1.XmlPullParser.START_TAG) { /* provider root */ }
                val image = xml.getAttributeResourceValue(namespace, "previewImage", 0)
                val preview = xml.getAttributeResourceValue(namespace, "previewLayout", 0)
                assertEquals(spec.preview, preview)
                assertEquals(spec.layout, xml.getAttributeResourceValue(namespace, "initialLayout", 0))
                assertEquals(context.resources.getResourceEntryName(preview), context.resources.getResourceEntryName(image))
                assertNotEquals(R.drawable.ic_widget, image)
                val bitmap = BitmapFactory.decodeResource(context.resources, image)
                assertNotNull(bitmap)
                assertEquals(spec.width * 2, bitmap.width)
                assertEquals(spec.height * 2, bitmap.height)
                bitmap.recycle()
                assertNotNull(RemoteViews(context.packageName, spec.preview).apply(context, FrameLayout(context)))
            }
        }
    }
}
