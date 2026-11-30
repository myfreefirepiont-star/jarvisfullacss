package com.example.service.calls

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.data.local.CallLogRecordEntity
import com.example.data.local.JarvisDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Real Android CallScreeningService for incoming call screening and transparent AI receptionist logging.
 * Note: Android restricts third-party apps from injecting live AI audio into cellular call uplink;
 * therefore this service provides honest caller screening, announcement, and user-approved callback/SMS drafts.
 */
class JarvisCallScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val handle = callDetails.handle?.schemeSpecificPart ?: "شماره ناشناس"
        val callerName = callDetails.callerDisplayName ?: "تماس ورودی"

        scope.launch {
            JarvisDatabase.getInstance(applicationContext).callLogDao().insert(
                CallLogRecordEntity(
                    callerNumber = handle,
                    callerName = callerName,
                    callerPurpose = "تماس غربالگری شده — در انتظار یادداشت یا پاسخ کاربر",
                    aiDisclosureNote = "دستیار هوش مصنوعی J.A.R.V.I.S. هویت غیرانسانی خود را به تماس‌گیرنده اعلام می‌کند و هرگز جای کاربر صحبت نمی‌کند.",
                    actionTaken = "SCREENED"
                )
            )
        }

        // Allow the call normally so the user keeps full control to Answer / Decline / Send AI Disclosure SMS
        respondToCall(callDetails, CallResponse.Builder().build())
    }
}

object CallAndMessageHelper {
    fun buildAiDisclosureSms(assistantName: String, userReason: String = ""): String {
        val base = "سلام، من $assistantName دستیار هوش مصنوعی هستم. کاربر در حال حاضر امکان پاسخگویی ندارد."
        return if (userReason.isBlank()) {
            "$base لطفاً هدف تماس و شماره برگشت خود را ارسال بفرمایید."
        } else {
            "$base پیام شما: $userReason"
        }
    }

    fun openDialer(context: Context, phone: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSmsComposer(context: Context, phone: String, message: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
