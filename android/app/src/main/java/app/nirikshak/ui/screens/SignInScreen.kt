package app.nirikshak.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.AuthHelpers
import app.nirikshak.data.PhoneStep
import app.nirikshak.ui.GoogleResult
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.requestGoogleIdToken
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.NirikshakLogo
import app.nirikshak.ui.doodle.NoteInk
import app.nirikshak.ui.doodle.NotebookCover
import app.nirikshak.ui.doodle.PencilProgress
import app.nirikshak.ui.doodle.StickyNote
import app.nirikshak.ui.theme.Nk
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val RESEND_SECONDS = 60

/** Shown while no user is signed in. Success flips AppRoot to the Join step through AppGraph.authUser. */
@Composable
fun SignInScreen(graph: AppGraph) {
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf("home") }   // home | email | phone
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit) {
        busy = true; error = null; info = null
        scope.launch {
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                error = e.message ?: "Sign-in failed. Try again."
            }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        NotebookCover(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                NirikshakLogo(size = if (mode == "home") 112.dp else 72.dp, drawOn = true, wordmark = true)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.signin_title), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        if (!online) {
            StickyNote(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(DoodleIcons.CloudOff, null, Modifier.size(24.dp), tint = NoteInk)
                    Text(
                        "  Signing in needs a network connection. After that the app works offline.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        error?.let { MessageRow(it, true) }
        info?.let { MessageRow(it, false) }
        if (busy) PencilProgress(Modifier.padding(bottom = 12.dp))

        when (mode) {
            "email" -> EmailForm(
                enabled = online && !busy,
                onSignIn = { e, p -> run { graph.signInWithEmail(e, p) } },
                onCreate = { e, p -> run { graph.createAccountWithEmail(e, p) } },
                onReset = { e -> run { graph.sendPasswordReset(e); info = "Password reset email sent to ${e.trim()}." } },
                onBack = { mode = "home"; error = null; info = null },
            )
            "phone" -> PhoneForm(
                enabled = online && !busy,
                run = ::run,
                startPhone = { e164 ->
                    val activity = context.findActivity() ?: throw IllegalStateException("Phone sign-in needs the app in the foreground.")
                    graph.startPhoneSignIn(e164, activity)
                },
                confirm = graph::confirmPhoneCode,
                onBack = { mode = "home"; error = null; info = null },
            )
            else -> {
                BigButton(
                    stringResource(R.string.signin_google),
                    onClick = {
                        val activity = context.findActivity()
                        if (activity == null) { error = "Google sign-in needs the app in the foreground." }
                        else run {
                            when (val r = requestGoogleIdToken(activity, context.getString(R.string.default_web_client_id))) {
                                is GoogleResult.Token -> graph.signInWithGoogleIdToken(r.idToken)
                                GoogleResult.Cancelled -> {}
                                is GoogleResult.Failed -> error = r.message
                            }
                        }
                    },
                    enabled = online && !busy,
                )
                Spacer(Modifier.height(12.dp))
                BigButton(stringResource(R.string.signin_email), { mode = "email"; error = null }, outlined = true, enabled = !busy)
                Spacer(Modifier.height(12.dp))
                BigButton(stringResource(R.string.signin_phone), { mode = "phone"; error = null }, outlined = true, enabled = !busy)
                Spacer(Modifier.height(20.dp))
                BigButton(stringResource(R.string.signin_demo), { run { graph.signInAnonymously() } }, outlined = true, enabled = online && !busy)
                Spacer(Modifier.height(8.dp))
                Text(
                    "The demo uses an anonymous account with synthetic data.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun EmailForm(
    enabled: Boolean,
    onSignIn: (String, String) -> Unit,
    onCreate: (String, String) -> Unit,
    onReset: (String) -> Unit,
    onBack: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val emailOk = AuthHelpers.isValidEmail(email)
    val passOk = AuthHelpers.isValidPassword(password)

    Text(if (creating) "Create account" else "Sign in with email", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        email, { email = it }, label = { Text("Email") }, singleLine = true, enabled = enabled,
        isError = touched && !emailOk, supportingText = { if (touched && !emailOk) Text("Enter a valid email address.") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        password, { password = it }, label = { Text("Password") }, singleLine = true, enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        isError = touched && !passOk,
        supportingText = { if (touched && !passOk) Text("At least ${AuthHelpers.MIN_PASSWORD} characters.") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    BigButton(
        if (creating) "Create account / खाता बनाएँ" else "Sign in / साइन इन",
        onClick = {
            touched = true
            if (emailOk && passOk) { if (creating) onCreate(email, password) else onSignIn(email, password) }
        },
        enabled = enabled,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ creating = !creating }, Modifier.heightIn(min = 48.dp)) {
            Text(if (creating) "I have an account" else "Create an account")
        }
        if (!creating) TextButton(
            onClick = { touched = true; if (emailOk) onReset(email) },
            modifier = Modifier.heightIn(min = 48.dp), enabled = enabled,
        ) { Text("Forgot password?") }
    }
    TextButton(onBack, Modifier.heightIn(min = 48.dp)) { Text("Back") }
}

@Composable
private fun PhoneForm(
    enabled: Boolean,
    run: (suspend () -> Unit) -> Unit,
    startPhone: suspend (String) -> PhoneStep,
    confirm: suspend (String, String) -> Unit,
    onBack: () -> Unit,
) {
    var country by rememberSaveable { mutableStateOf("+91") }
    var number by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var code by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(0) }
    val e164 = AuthHelpers.normalizePhone(country, number)

    LaunchedEffect(verificationId, secondsLeft) {
        if (verificationId != null && secondsLeft > 0) { delay(1000); secondsLeft-- }
    }

    fun send() {
        touched = true
        val target = e164 ?: return
        run {
            val step = startPhone(target)
            // Verified: AppGraph.authUser flips and AppRoot leaves this screen.
            if (step is PhoneStep.CodeSent) { verificationId = step.verificationId; secondsLeft = RESEND_SECONDS; code = "" }
        }
    }

    Text("Sign in with phone", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    if (verificationId == null) {
        Row(verticalAlignment = Alignment.Top) {
            OutlinedTextField(
                country, { country = it.filter { c -> c.isDigit() || c == '+' }.take(4) }, label = { Text("Code") },
                singleLine = true, enabled = enabled, modifier = Modifier.width(96.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                number, { number = it }, label = { Text("Phone number") }, singleLine = true, enabled = enabled,
                isError = touched && e164 == null,
                supportingText = { if (touched && e164 == null) Text("Enter a valid phone number.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        BigButton("Send code / कोड भेजें", onClick = ::send, enabled = enabled)
    } else {
        Text("Code sent to $e164", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("6-digit code") }, singleLine = true, enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        BigButton(
            "Verify / पुष्टि करें",
            onClick = { val id = verificationId ?: return@BigButton; run { confirm(id, code) } },
            enabled = enabled && AuthHelpers.isValidCode(code),
        )
        TextButton(onClick = ::send, enabled = enabled && secondsLeft == 0, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (secondsLeft > 0) "Resend code in ${secondsLeft}s" else "Resend code")
        }
        TextButton({ verificationId = null; code = "" }, Modifier.heightIn(min = 48.dp)) { Text("Change number") }
    }
    TextButton(onBack, Modifier.heightIn(min = 48.dp)) { Text("Back") }
}

/** Error (cross + text) or info (tick + text) line. Meaning is carried by the icon, not only colour. */
@Composable
internal fun MessageRow(text: String, isError: Boolean) {
    val nk = Nk.palette
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (isError) DoodleIcons.Warning else DoodleIcons.Check, null, Modifier.size(22.dp),
            tint = if (isError) nk.stampFail else nk.stampPass,
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (isError) nk.stampFail else nk.ink)
    }
}
