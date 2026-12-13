package app.kadr.studio

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

/**
 * منتقي ملفات يفتح «متصفح الملفات» الرسمي في أندرويد (OpenDocument) بدل منتقي صور Google المباشر،
 * لأن أندرويد 13+ يحوّل GET_CONTENT للصور والفيديو إلى منتقي صور Google تلقائياً.
 * من القائمة الجانبية يمكن اختيار الفيديوهات أو التنزيلات أو غيرها، ويطلب ملفات الجهاز فقط.
 */
class LocalFilePicker : ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = input
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/** نفس المنتقي لكن لعدة ملفات (متصفح الملفات بدل منتقي صور Google). */
class LocalMultiFilePicker : ActivityResultContract<String, List<Uri>>() {
    override fun createIntent(context: Context, input: String): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = input
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || intent == null) return emptyList()
        val out = mutableListOf<Uri>()
        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { out.add(it) }
        } else {
            intent.data?.let { out.add(it) }
        }
        return out
    }
}
