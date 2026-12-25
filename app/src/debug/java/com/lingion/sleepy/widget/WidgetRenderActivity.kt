package com.lingion.sleepy.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import com.lingion.sleepy.util.LocaleHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 调试用 Activity：用生产渲染器画一个桌面小组件，显示在屏幕上，
 * 并把原始位图存成 PNG，供截图脚本取走。
 *
 * Intent extra `widget` 取 today、twoday、weeklist、weekview、weekgrid（缺省），
 * 默认 300x250dp；名字加 `_wide` 后缀则为 300x160dp。也可用整数参数 width、height 指定 dp 尺寸。
 * PNG 位于 `<应用私有目录>/files/widget_render/<widget>.png`，渲染失败时不会留下文件。
 */
class WidgetRenderActivity : Activity() {

    private val scope = MainScope()

    /** 与 MainActivity 一致，按应用内语言渲染，否则星期等文字会跟随系统语言。 */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapDefault(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val which = intent.getStringExtra("widget") ?: "weekgrid"
        // 与 widget_info 的 L、M 两档一致
        val wDp = intent.getIntExtra("width", 300).toFloat()
        val hDp = intent.getIntExtra("height", if (which.endsWith(WIDE_SUFFIX)) 160 else 250).toFloat()
        Log.d(TAG, "rendering widget=$which, size=${wDp}x${hDp}dp")

        // FrameLayout: 居中 ImageView 展示 widget bitmap
        // [intentional custom] 调试 Activity 截图底板, 非 widget 主题色 —
        // 与 widget RemoteViews 走 resolveSchemePublic 派生的实际底色无关。
        val root = FrameLayout(this).apply {
            setBackgroundColor(0xFF1A1A2E.toInt())
        }
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Widget Preview"
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ).apply {
            setMargins(0, 0, 0, 0)
        }
        root.addView(img, params)
        setContentView(root)

        scope.launch {
            val png = File(filesDir, "widget_render/$which.png")
            try {
                png.delete()
                val bmp = renderWidgetBitmap(which.removeSuffix(WIDE_SUFFIX), wDp, hDp)
                img.setImageBitmap(bmp)
                savePng(bmp, png)
            } catch (e: Throwable) {
                Log.e(TAG, "render failed", e)
                img.setBackgroundColor(Color.RED)
            }
        }
    }

    private suspend fun renderWidgetBitmap(which: String, wDp: Float, hDp: Float): Bitmap {
        return when (which) {
            "today" -> {
                // issue#44: 数据装载走 loadDataSync → HolidayTransferHelper.courseDayForDate
                WidgetBitmapRenderers.renderToday(
                    this,
                    TodayWidgetReceiver.loadDataSync(this, AppWidgetManager.INVALID_APPWIDGET_ID),
                    wDp, hDp
                )
            }
            "twoday" -> {
                WidgetBitmapRenderers.renderTwoDay(
                    this,
                    TwoDayWidgetReceiver.loadDataSync(this, AppWidgetManager.INVALID_APPWIDGET_ID),
                    wDp, hDp
                )
            }
            "weeklist" -> {
                WidgetBitmapRenderers.renderWeekList(
                    this,
                    WeekListWidgetReceiver.loadDataSync(this, AppWidgetManager.INVALID_APPWIDGET_ID),
                    wDp, hDp
                )
            }
            "weekview" -> {
                WidgetBitmapRenderers.renderWeekView(
                    this,
                    WeekViewWidgetReceiver.loadDataSync(this, AppWidgetManager.INVALID_APPWIDGET_ID),
                    wDp, hDp
                )
            }
            else -> {
                // Debug 预览不是真实 widget 实例 — 传 INVALID_APPWIDGET_ID 让 binding 查找短路, 落到默认表
                val data = WeekGridWidgetProvider.loadWeekData(
                    this, AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val density = resources.displayMetrics.density
                val w = (wDp * density).toInt()
                val h = (hDp * density).toInt()
                WeekGridWidgetProvider.renderBitmap(this, data, w, h)
            }
        }
    }

    /** 先写临时文件再改名，读取方不会拿到写了一半的 PNG。 */
    private suspend fun savePng(bmp: Bitmap, target: File) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        check(tmp.renameTo(target)) { "cannot write $target" }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WidgetRender"
        private const val WIDE_SUFFIX = "_wide"

        /** 启动入口：渲染指定 widget */
        fun start(activity: android.app.Activity, which: String) {
            activity.startActivity(
                android.content.Intent(activity, WidgetRenderActivity::class.java)
                    .putExtra("widget", which)
            )
        }
    }
}
