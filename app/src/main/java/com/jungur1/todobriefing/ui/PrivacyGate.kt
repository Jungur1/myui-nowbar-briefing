package com.jungur1.todobriefing.ui

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

private const val modes = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

@Composable
private fun authenticate(): (() -> Unit) -> Unit {
    val ctx=LocalContext.current
    var signal by remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(ctx) { onDispose { signal?.cancel() } }
    return { success ->
        if (signal==null) {
            val next=CancellationSignal()
            signal=next
            BiometricPrompt.Builder(ctx).setTitle("투두브리핑 본인 확인").setAllowedAuthenticators(modes)
                .build().authenticate(next,ctx.mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {
                        if(signal===next && !next.isCanceled) { signal=null; success() }
                    }
                    override fun onAuthenticationError(code:Int, message:CharSequence) {
                        signal=null
                        Toast.makeText(ctx,message,Toast.LENGTH_SHORT).show()
                    }
                })
        }
    }
}

@Composable
private fun lockEnabled(key:String):Boolean {
    val prefs=LocalContext.current.getSharedPreferences("screen_lock",Context.MODE_PRIVATE)
    var enabled by remember(key) { mutableStateOf(prefs.getBoolean(key,false)) }
    DisposableEffect(prefs,key) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
            if(k==key) enabled=prefs.getBoolean(key,false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

@Composable
internal fun LockOptions(p:TimeGlassPalette) {
    val ctx=LocalContext.current
    val verify=authenticate()
    for ((key,title) in listOf("app" to "앱 화면 잠금","journal" to "일기 잠금")) {
        ToggleRow(title,"생체 인증 또는 기기 잠금으로 엽니다. 위젯·알림·서버에는 적용되지 않습니다.",lockEnabled(key),p) { next ->
            verify { ctx.getSharedPreferences("screen_lock",0).edit().putBoolean(key,next).apply() }
        }
    }
}

@Composable
internal fun ScreenGate(key:String, content:@Composable ()->Unit) {
    val enabled=lockEnabled(key)
    val owner=LocalLifecycleOwner.current
    var granted by remember(enabled,owner) { mutableStateOf(false) }
    DisposableEffect(owner,enabled) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) granted=false }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (!enabled || granted) content() else {
        val verify=authenticate()
        Surface(Modifier.fillMaxWidth().then(if(key=="app") Modifier.fillMaxHeight() else Modifier.height(150.dp))) {
            Box(contentAlignment=Alignment.Center) {
                Button({ verify { granted=true } }) { Text(if(key=="app") "앱 잠금 해제" else "일기 잠금 해제") }
            }
        }
    }
}
