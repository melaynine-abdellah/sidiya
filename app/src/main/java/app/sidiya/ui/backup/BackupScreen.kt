package app.sidiya.ui.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.export.BackupCrypto
import app.sidiya.export.BackupFile
import app.sidiya.export.BackupRepository
import app.sidiya.export.NewerBackupException
import app.sidiya.export.NotABackupException
import app.sidiya.export.WrongPasswordException
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.Panel
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.SwitchRow
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BackupState(
    val working: Boolean = false,
    /** String resource of the last result. */
    val message: Int? = null,
    /** A file was chosen and waits for its password. */
    val fileChosen: Boolean = false,
    val preview: BackupRepository.Preview? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(@ApplicationContext private val context: Context, private val repo: BackupRepository) : ViewModel() {
    private val _state = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = _state
    private var file: ByteArray? = null
    private var opened: BackupFile? = null

    fun save(to: Uri, password: String, texts: Boolean) = work(R.string.backup_failed) {
        val bytes = BackupCrypto.encrypt(repo.create(texts).toJson(), password.toCharArray())
        (context.contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { it.write(bytes) }
        // Read back: a full disk or a broken cloud folder must not pass for a backup.
        if (!read(to).contentEquals(bytes)) throw IOException()
        BackupState(message = R.string.backup_saved)
    }

    fun choose(from: Uri) = work(R.string.backup_not_ours) {
        opened = null
        file = read(from).takeIf(BackupCrypto::isBackup) ?: throw NotABackupException()
        BackupState(fileChosen = true)
    }

    fun open(password: String) = work(R.string.backup_wrong) {
        val backup = BackupFile.fromJson(BackupCrypto.decrypt(file ?: return@work BackupState(), password.toCharArray()))
        opened = backup
        BackupState(fileChosen = true, preview = repo.preview(backup))
    }

    fun restore() = work(R.string.backup_wrong) {
        repo.restore(opened ?: return@work BackupState())
        file = null
        opened = null
        BackupState(message = R.string.backup_restored)
    }

    private fun read(uri: Uri): ByteArray = (context.contentResolver.openInputStream(uri) ?: throw IOException()).use { it.readBytes() }

    private fun work(failure: Int, block: suspend () -> BackupState) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, message = null) }
        viewModelScope.launch {
            _state.value = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = when (e) {
                    is WrongPasswordException -> R.string.backup_wrong
                    is NewerBackupException -> R.string.backup_too_new
                    is NotABackupException -> R.string.backup_not_ours
                    else -> failure
                }
                BackupState(message = message, fileChosen = file != null)
            }
        }
    }
}

/** Spec §10: one encrypted file, in a place the user chooses. */
@Composable
fun BackupScreen(onBack: () -> Unit, vm: BackupViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    // Passwords stay in memory only: saved instance state is written to disk.
    var pending by remember { mutableStateOf("" to false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.save(uri, pending.first, pending.second)
        pending = "" to false
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::choose) }
    BackupContent(
        state, onBack, onSave = { password, texts -> pending = password to texts; create.launch("sidiya-${LocalDate.now()}.mahfaza") },
        onChoose = { pick.launch(arrayOf("*/*")) }, onOpen = vm::open, onRestore = vm::restore,
    )
}

@Composable
internal fun BackupContent(
    s: BackupState, onBack: () -> Unit, onSave: (String, Boolean) -> Unit, onChoose: () -> Unit, onOpen: (String) -> Unit, onRestore: () -> Unit,
) {
    val format = LocalFormat.current
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var texts by remember { mutableStateOf(true) }
    var opening by remember { mutableStateOf("") }
    SidiyaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(stringResource(R.string.backup), onBack = onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                val message = if (s.working) R.string.backup_working else s.message
                val said = lastOf(message)
                Unfold(message != null) { if (said != null) Notice(stringResource(said), Modifier.padding(bottom = 14.dp)) }
                Panel(Modifier.fillMaxWidth()) {
                    Title(stringResource(R.string.backup_save), stringResource(R.string.backup_save_body))
                    PasswordField(password, { password = it }, R.string.backup_password, if (password.isNotEmpty() && password.length < MIN) R.string.backup_password_short else null)
                    PasswordField(again, { again = it }, R.string.backup_password_again, if (again.isNotEmpty() && !password.startsWith(again)) R.string.backup_password_differs else null)
                    Text(stringResource(R.string.backup_password_warning), fontSize = 13.sp, color = SidiyaColors.Amber)
                    Spacer(Modifier.height(12.dp))
                    SwitchRow(stringResource(R.string.backup_with_texts), null, texts, { texts = it })
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        stringResource(R.string.backup_save), { onSave(password, texts); password = ""; again = "" },
                        Modifier.fillMaxWidth(), enabled = !s.working && password.length >= MIN && password == again,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Title(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_body))
                    val p = s.preview
                    when {
                        p != null -> {
                            Text(stringResource(R.string.backup_preview, format.dayTime(p.createdAt)), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            listOf(
                                R.string.backup_preview_new to p.new, R.string.backup_preview_updated to p.updated,
                                R.string.backup_preview_known to p.known, R.string.backup_preview_categories to p.newCategories,
                            ).forEach { (text, n) -> Text(stringResource(text, format.number(n)), fontSize = 14.sp, lineHeight = 22.sp, color = SidiyaColors.Muted) }
                            Spacer(Modifier.height(14.dp))
                            if (p.new + p.updated + p.newCategories == 0) Text(stringResource(R.string.backup_nothing_new), fontSize = 14.sp)
                            else PrimaryButton(stringResource(R.string.backup_restore_now), onRestore, Modifier.fillMaxWidth(), enabled = !s.working)
                        }
                        s.fileChosen -> {
                            PasswordField(opening, { opening = it }, R.string.backup_password, null)
                            PrimaryButton(
                                stringResource(R.string.backup_open), { onOpen(opening); opening = "" }, Modifier.fillMaxWidth(),
                                enabled = !s.working && opening.isNotEmpty(),
                            )
                        }
                    }
                    if (p != null || s.fileChosen) Spacer(Modifier.height(10.dp))
                    SmallButton(stringResource(R.string.backup_choose_file), onChoose, Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

private const val MIN = 8

@Composable
private fun Title(title: String, body: String) {
    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Text(body, fontSize = 13.sp, lineHeight = 19.sp, color = SidiyaColors.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: Int, problem: Int?) {
    OutlinedTextField(
        value, onChange, label = { Text(stringResource(label)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), isError = problem != null,
        supportingText = problem?.let { { Text(stringResource(it)) } }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    )
}
