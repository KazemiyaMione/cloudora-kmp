package com.cloudora.app.pay

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.alipay.sdk.app.OpenAuthTask
import com.alipay.sdk.app.PayTask
import java.net.URLDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AlipayLauncher {

    const val OPEN_AUTH_SCHEME = "cloudorakmp"

    data class AlipayPayResult(
        val resultStatus: String,
        val memo: String,
        val rawResult: String,
        val isSuccess: Boolean,
    )

    data class AlipayAuthResult(
        val resultCode: Int,
        val memo: String,
        val isSuccess: Boolean,
    )

    private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"
    private const val PGA_MINI_PROGRAM_APP_ID = "2019061465519660"
    private const val PGA_SIGN_APP_ID = "60000157"

    fun launchPgaOpenAuthSdk(
        activity: Activity,
        signStr: String,
        onResult: (AlipayAuthResult) -> Unit,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val trimmed = signStr.trim()
        if (trimmed.isEmpty()) {
            mainHandler.post {
                onResult(AlipayAuthResult(resultCode = -1, memo = "签约参数为空", isSuccess = false))
            }
            return
        }
        val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        try {
            val params = hashMapOf("sign_params" to decoded)
            OpenAuthTask(activity).execute(
                OPEN_AUTH_SCHEME,
                OpenAuthTask.BizType.Deduct,
                params,
                OpenAuthTask.Callback { code, memo, _ ->
                    mainHandler.post {
                        onResult(
                            AlipayAuthResult(
                                resultCode = code,
                                memo = memo.orEmpty(),
                                isSuccess = code == OpenAuthTask.OK || code == 9000,
                            ),
                        )
                    }
                },
                true,
            )
        } catch (t: Throwable) {
            mainHandler.post {
                onResult(
                    AlipayAuthResult(
                        resultCode = -1,
                        memo = "调起支付宝免密签约失败：${t.message ?: "未知错误"}",
                        isSuccess = false,
                    ),
                )
            }
        }
    }

    suspend fun payWithAlipaySdk(
        activity: Activity,
        orderInfo: String,
    ): AlipayPayResult {
        val trimmed = orderInfo.trim()
        if (trimmed.isEmpty()) {
            return AlipayPayResult(
                resultStatus = "ERR",
                memo = "支付参数为空",
                rawResult = "",
                isSuccess = false,
            )
        }
        return try {
            withContext(Dispatchers.IO) {
                val map = PayTask(activity).payV2(trimmed, true)
                val resultStatus = map["resultStatus"].orEmpty()
                val memo = map["memo"].orEmpty()
                val rawResult = map["result"].orEmpty().ifBlank { map.toString() }
                AlipayPayResult(
                    resultStatus = resultStatus,
                    memo = memo,
                    rawResult = rawResult,
                    isSuccess = resultStatus == "9000",
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AlipayPayResult(
                resultStatus = "ERR",
                memo = t.message ?: "调起支付宝失败",
                rawResult = "",
                isSuccess = false,
            )
        }
    }

    fun isAlipayInstalled(context: Context): Boolean {
        val pm = context.packageManager
        val hasPackage = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(ALIPAY_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(ALIPAY_PACKAGE, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        if (hasPackage) return true

        val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("alipays://platformapi/startapp"))
        return probeIntent.resolveActivity(pm) != null
    }

    /**
     * 拉起支付宝小程序「积分兑代金券」页面。
     *
     * 原 App 逻辑：`y3.a.c(context, "uid=" + uid)` →
     * `alipays://platformapi/startapp?appId=2019061465519660&page=/task/receive&query=uid%3D{uid}`。
     * 积分与代金券的换算见 `com.cloudora.kmp.points.PointsDeduction`。
     */
    fun launchPointsVoucher(context: Context, uid: String): Result<Unit> {
        val trimmedUid = uid.trim()
        if (trimmedUid.isEmpty()) {
            return Result.failure(IllegalStateException("缺少用户 UID，无法打开积分代金券页面"))
        }
        if (!isAlipayInstalled(context)) {
            return Result.failure(IllegalStateException("未检测到支付宝客户端，请先安装支付宝后重试"))
        }
        val url = com.cloudora.kmp.points.PointsDeduction.voucherUrl(trimmedUid)
        return launchViewIntent(context, url)
    }

    fun launchCloudoraMiniProgram(context: Context): Result<Unit> {
        if (!isAlipayInstalled(context)) {
            return Result.failure(IllegalStateException("未检测到支付宝客户端，请先安装支付宝后重试"))
        }
        val uri = "alipays://platformapi/startapp?appId=$PGA_MINI_PROGRAM_APP_ID"
        return launchViewIntent(context, uri)
    }

    fun launchPgaMiniProgram(context: Context, pgaCode: String): Result<Unit> {
        val trimmed = pgaCode.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("代付签约码为空"))
        }
        if (!isAlipayInstalled(context)) {
            return Result.failure(IllegalStateException("未检测到支付宝客户端，请先安装支付宝后重试"))
        }
        val uri = "alipays://platformapi/startapp?appId=$PGA_MINI_PROGRAM_APP_ID" +
            "&page=/task/pouch&query=pgacode=${Uri.encode(trimmed)}"
        return launchViewIntent(context, uri)
    }

    fun launchPgaSignString(context: Context, signStr: String): Result<Unit> {
        val trimmed = signStr.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("签约参数为空"))
        }
        val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        val targetUri = when {
            decoded.startsWith("alipays://", ignoreCase = true) ||
                decoded.startsWith("https://", ignoreCase = true) ||
                decoded.startsWith("http://", ignoreCase = true) -> decoded

            else -> {
                "alipays://platformapi/startapp?appId=$PGA_SIGN_APP_ID" +
                    "&appClearTop=false&startMultApp=YES&sign_params=${Uri.encode(trimmed)}"
            }
        }
        if (targetUri.startsWith("alipays://", ignoreCase = true) && !isAlipayInstalled(context)) {
            return Result.failure(IllegalStateException("未检测到支付宝客户端，请先安装支付宝后重试"))
        }
        return launchViewIntent(context, targetUri)
    }

    fun launchOrderInfoOrCopy(context: Context, orderInfo: String): String {
        val trimmed = orderInfo.trim()
        if (trimmed.isEmpty()) {
            return "支付参数为空"
        }
        copyToClipboard(context, "Cloudora Alipay Order", trimmed)

        val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        val launchUrl = when {
            trimmed.startsWith("alipays://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed

            decoded.startsWith("alipays://", ignoreCase = true) ||
                decoded.startsWith("https://", ignoreCase = true) ||
                decoded.startsWith("http://", ignoreCase = true) -> decoded

            else -> null
        }

        if (launchUrl != null) {
            if (launchUrl.startsWith("alipays://", ignoreCase = true) && !isAlipayInstalled(context)) {
                return "已复制支付参数到剪贴板（未检测到支付宝客户端）"
            }
            val launched = launchViewIntent(context, launchUrl)
            return if (launched.isSuccess) {
                "已复制支付参数并尝试拉起支付宝"
            } else {
                "已复制支付参数到剪贴板（拉起失败：${launched.exceptionOrNull()?.message ?: "无法打开"}）"
            }
        }

        return if (isAlipayInstalled(context)) {
            "已复制支付宝订单参数到剪贴板（标准 SDK 参数，请在支付宝或支持环境中完成支付）"
        } else {
            "已复制支付宝订单参数到剪贴板（未检测到支付宝客户端）"
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
    }

    private fun launchViewIntent(context: Context, uriString: String): Result<Unit> {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("未检测到可处理该链接的支付宝客户端"))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("拉起支付宝失败：${t.message ?: "未知错误"}", t))
        }
    }
}
