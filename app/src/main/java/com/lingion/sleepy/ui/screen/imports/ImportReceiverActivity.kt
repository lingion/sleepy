package com.lingion.sleepy.ui.screen.imports

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.lingion.sleepy.MainActivity
import com.lingion.sleepy.R
import com.lingion.sleepy.data.parser.ImportText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 外部 app (文件管理器、邮件附件、其他课表 app) 通过 ACTION_VIEW 打开 json 课表时, 先到这里:
 * 1. 读 URI 内容
 * 2. 解析为 ParseResult
 * 3. 跳到 MainActivity, 文本经 companion.pendingImportText 传递, 由 ImportSheet 接收并弹预览对话框
 *
 * 这样:
 * - intent-filter 干净, MainActivity 不需要处理 VIEW, 避免 singleTask launchMode 边界问题
 * - 用户体验: 外部打开 json -> Sleepy 启动 -> 自动弹导入预览 -> 一键确认
 */
class ImportReceiverActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.lingion.sleepy.util.LocaleHelper.wrapDefault(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri: Uri? = intent?.data
        if (uri == null) {
            finishWithError(getString(R.string.cannot_read_file))
            return
        }

        lifecycleScope.launch {
            try {
                // file:// 按本地路径读, content:// (SAF) 走 ContentResolver; 编码与大小上限见 ImportText。
                val text = withContext(Dispatchers.IO) {
                    if (uri.scheme == "file") {
                        uri.path?.let { java.io.File(it).inputStream().use(ImportText::read) }
                    } else {
                        contentResolver.openInputStream(uri)?.use(ImportText::read)
                    }
                }
                if (text.isNullOrBlank()) {
                    finishWithError(getString(R.string.import_content_empty))
                    return@launch
                }

                // 通过 companion.pendingImportText 透传到 MainActivity, 不依赖 Intent extra
                com.lingion.sleepy.MainActivity.pendingImportText = text

                val forward = Intent(this@ImportReceiverActivity, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_FROM_IMPORT_RECEIVER, true)
                }
                startActivity(forward)
                finish()
            } catch (e: ImportText.TooLargeException) {
                finishWithError(getString(R.string.import_file_too_large, ImportText.MAX_MEGABYTES))
            } catch (e: Exception) {
                android.util.Log.e("Sleepy", "external import failed", e)
                finishWithError(getString(R.string.read_failed, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private fun finishWithError(msg: String) {
        // 跳回 MainActivity, 由添加课表页弹出失败原因
        MainActivity.pendingImportError = msg
        val fallback = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        try {
            startActivity(fallback)
        } catch (_: Exception) {
            // ignore
        }
        finish()
    }

    companion object {
        const val EXTRA_FROM_IMPORT_RECEIVER = "extra_from_import_receiver"
        const val EXTRA_IMPORT_TEXT = "extra_import_text"
    }
}