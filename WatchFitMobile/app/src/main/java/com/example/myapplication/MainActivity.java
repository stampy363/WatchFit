package com.example.myapplication;

import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.PermissionController;

import com.example.myapplication.health.HealthConnectReader;
import com.example.myapplication.health.HealthReadResult;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS = "watchfit_connection";
    private static final String KEY_URL = "api_url";
    private static final String KEY_API_KEY = "api_key";

    private ActivityResultLauncher<Set<String>> permissionLauncher;
    private HealthConnectReader healthReader;
    private EditText apiUrlInput;
    private EditText apiKeyInput;
    private TextView statusText;
    private TextView dashboardText;
    private Button syncButton;
    private Button refreshButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        healthReader = new HealthConnectReader(getApplicationContext());

        permissionLauncher = registerForActivityResult(
                PermissionController.createRequestPermissionResultContract(
                        HealthConnectReader.PROVIDER_PACKAGE
                ),
                granted -> {
                    if (granted.containsAll(HealthConnectReader.PERMISSIONS)) {
                        setStatus("Все разрешения Health Connect предоставлены. Можно синхронизировать данные.");
                    } else {
                        setStatus("Предоставлено разрешений: " + granted.size() + "/5. Разреши нужные показатели в Health Connect.");
                    }
                }
        );

        setContentView(createContent());
        updateAvailability();
    }

    private ScrollView createContent() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(28));
        root.setBackgroundColor(0xFFF4F6FA);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("WatchFit");
        title.setTextSize(30);
        title.setTextColor(0xFF111827);
        title.setPadding(0, 0, 0, dp(4));
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Amazfit Pace A1612 · Zepp → Health Connect → WatchFit API");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF526071);
        root.addView(subtitle, matchWrap());

        addLabel(root, "Адрес компьютера с API (LAN URL)");
        apiUrlInput = new EditText(this);
        apiUrlInput.setSingleLine(true);
        apiUrlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        apiUrlInput.setHint("http://192.168.0.100:8080");
        root.addView(apiUrlInput, matchWrap());

        addLabel(root, "API key");
        apiKeyInput = new EditText(this);
        apiKeyInput.setSingleLine(true);
        apiKeyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(apiKeyInput, matchWrap());

        loadSettings();

        Button saveButton = makeButton("Сохранить адрес и ключ");
        saveButton.setOnClickListener(v -> saveSettings());
        root.addView(saveButton, matchWrap());

        Button testButton = makeButton("1. Проверить подключение к API");
        testButton.setOnClickListener(v -> testConnection());
        root.addView(testButton, matchWrap());

        Button permissionsButton = makeButton("2. Разрешения Health Connect");
        permissionsButton.setOnClickListener(v -> requestHealthPermissions());
        root.addView(permissionsButton, matchWrap());

        syncButton = makeButton("3. Считать данные Zepp и отправить в API");
        syncButton.setOnClickListener(v -> readAndUpload());
        root.addView(syncButton, matchWrap());

        refreshButton = makeButton("4. Обновить показатели из базы API");
        refreshButton.setOnClickListener(v -> refreshDashboard());
        root.addView(refreshButton, matchWrap());

        addLabel(root, "Показатели, сохранённые в WatchFit API");
        dashboardText = new TextView(this);
        dashboardText.setText("Пока нет загруженных данных. Сначала подключись к API и синхронизируй Zepp.");
        dashboardText.setTextSize(15);
        dashboardText.setTextColor(0xFF111827);
        dashboardText.setPadding(dp(14), dp(14), dp(14), dp(14));
        dashboardText.setBackgroundColor(0xFFFFFFFF);
        root.addView(dashboardText, matchWrap());

        addLabel(root, "Состояние");
        statusText = new TextView(this);
        statusText.setTextSize(13);
        statusText.setTextColor(0xFF334155);
        statusText.setPadding(0, dp(8), 0, 0);
        root.addView(statusText, matchWrap());

        TextView note = new TextView(this);
        note.setText("Важно: компьютер и телефон должны иметь сетевой маршрут друг к другу (обычно одна Wi-Fi/LAN сеть). Если телефон только на мобильном интернете, а API запущен на компьютере с частным адресом 192.168.x.x, подключение между ними без VPN, публичного адреса или туннеля невозможно. Zepp должен заранее синхронизировать часы с Health Connect.");
        note.setTextSize(12);
        note.setTextColor(0xFF687386);
        note.setPadding(0, dp(18), 0, 0);
        root.addView(note, matchWrap());

        return scroll;
    }

    private void loadSettings() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        apiUrlInput.setText(prefs.getString(KEY_URL, ""));
        apiKeyInput.setText(prefs.getString(KEY_API_KEY, ""));
    }

    private boolean saveSettings() {
        String url = apiUrlInput.getText().toString().trim();
        String key = apiKeyInput.getText().toString().trim();
        if (url.isEmpty() || key.isEmpty()) {
            setStatus("Укажи LAN URL API и API key.");
            return false;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_URL, url)
                .putString(KEY_API_KEY, key)
                .apply();
        setStatus("Настройки подключения сохранены на телефоне.");
        return true;
    }

    private void testConnection() {
        if (!saveSettings()) return;
        String baseUrl = getBaseUrl();
        setStatus("Проверяю " + baseUrl + "/api/health ...");
        BackendClient.checkHealth(baseUrl, new BackendClient.JsonCallback() {
            @Override
            public void onComplete(JSONObject result) {
                String status = result.optString("status", "UNKNOWN");
                String database = result.optString("database", "UNKNOWN");
                setStatus("API: " + status + "\nБаза данных: " + database);
                if ("UP".equals(status) && "UP".equals(database)) {
                    refreshDashboard();
                }
            }

            @Override
            public void onError(String message) {
                setStatus("Не удалось подключиться: " + message
                        + "\nПроверь IP компьютера, порт 8080, Windows Firewall и общую LAN-сеть.");
            }
        });
    }

    private void requestHealthPermissions() {
        int sdkStatus = HealthConnectClient.getSdkStatus(this, HealthConnectReader.PROVIDER_PACKAGE);
        if (sdkStatus == HealthConnectClient.SDK_UNAVAILABLE) {
            setStatus("Health Connect недоступен на устройстве. Установи его из Google Play.");
            return;
        }
        if (sdkStatus == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            setStatus("Установи или обнови Health Connect из Google Play и повтори.");
            return;
        }
        permissionLauncher.launch(HealthConnectReader.PERMISSIONS);
    }

    private void readAndUpload() {
        if (!saveSettings()) return;
        syncButton.setEnabled(false);
        setStatus("Читаю записи Zepp из Health Connect за последние 30 дней...");
        healthReader.readLastThirtyDays(new HealthConnectReader.Callback() {
            @Override
            public void onSuccess(HealthReadResult result) {
                if (result.getMetrics().isEmpty()) {
                    setStatus("Записей Zepp не найдено. Открой Zepp, синхронизируй Amazfit Pace и проверь разрешения Health Connect.");
                    syncButton.setEnabled(true);
                    return;
                }
                setStatus("Найдено записей: " + result.getMetrics().size()
                        + "\nИсточники: " + result.getSources()
                        + "\nОтправляю показатели в WatchFit API...");
                BackendClient.upload(getBaseUrl(), getApiKey(), result, new BackendClient.MessageCallback() {
                    @Override
                    public void onComplete(String message) {
                        setStatus(message + "\nЗагружаю сохранённые показатели...");
                        syncButton.setEnabled(true);
                        refreshDashboard();
                    }

                    @Override
                    public void onError(String message) {
                        setStatus("Не удалось отправить данные: " + message
                                + "\nДанные остаются в Health Connect. Повтори синхронизацию, когда сервер будет доступен.");
                        syncButton.setEnabled(true);
                    }
                });
            }

            @Override
            public void onError(String message) {
                setStatus("Ошибка Health Connect: " + message);
                syncButton.setEnabled(true);
            }
        });
    }

    private void refreshDashboard() {
        if (!saveSettings()) return;
        refreshButton.setEnabled(false);
        setStatus("Получаю показатели из базы WatchFit...");
        BackendClient.loadDashboard(getBaseUrl(), getApiKey(), new BackendClient.DashboardCallback() {
            @Override
            public void onComplete(JSONObject summary, JSONArray metrics) {
                dashboardText.setText(formatDashboard(summary, metrics));
                statusText.setText("Данные успешно загружены из WatchFit API. Записей в выборке: "
                        + summary.optInt("records", metrics.length()));
                refreshButton.setEnabled(true);
            }

            @Override
            public void onError(String message) {
                setStatus("Не удалось получить данные: " + message);
                refreshButton.setEnabled(true);
            }
        });
    }

    private String formatDashboard(JSONObject summary, JSONArray metrics) {
        StringBuilder text = new StringBuilder();
        text.append("СЕГОДНЯ\n");
        text.append("Шаги: ").append(summary.optLong("steps", 0)).append("\n");
        text.append("Пульс: ").append(formatValue(summary, "heartRateLatestBpm", " bpm"))
                .append(" (средний ").append(formatValue(summary, "heartRateAverageBpm", " bpm")).append(")\n");
        text.append("SpO₂: ").append(formatValue(summary, "spo2LatestPercent", "%")).append("\n");
        long sleep = summary.optLong("sleepMinutes", 0);
        text.append("Сон: ").append(sleep / 60).append(" ч ").append(sleep % 60).append(" мин\n");
        long workouts = summary.optLong("workoutMinutes", 0);
        text.append("Тренировки: ").append(summary.optLong("workoutSessions", 0))
                .append(" · ").append(workouts).append(" мин\n");
        text.append("Всего записей за сегодня: ").append(summary.optInt("records", 0));

        text.append("\n\nПОСЛЕДНИЕ ЗАПИСИ (до 15)\n");
        int count = Math.min(metrics.length(), 15);
        if (count == 0) text.append("Записей пока нет.");
        for (int i = 0; i < count; i++) {
            JSONObject row = metrics.optJSONObject(i);
            if (row == null) continue;
            text.append("• ").append(row.optString("type", "metric"))
                    .append(": ").append(row.opt("value"))
                    .append(" ").append(row.optString("unit", ""))
                    .append("\n  ").append(row.optString("measuredAt", ""))
                    .append("\n");
        }
        return text.toString();
    }

    private String formatValue(JSONObject object, String key, String suffix) {
        if (object.isNull(key)) return "—";
        double value = object.optDouble(key, Double.NaN);
        if (Double.isNaN(value)) return "—";
        return String.format(Locale.getDefault(), "%.1f%s", value, suffix);
    }

    private String getBaseUrl() { return apiUrlInput.getText().toString().trim(); }
    private String getApiKey() { return apiKeyInput.getText().toString().trim(); }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        return button;
    }

    private void updateAvailability() {
        int status = HealthConnectClient.getSdkStatus(this, HealthConnectReader.PROVIDER_PACKAGE);
        if (status == HealthConnectClient.SDK_AVAILABLE) {
            setStatus("Health Connect доступен. 1) Выдай разрешения, 2) синхронизируй Zepp, 3) проверь API.");
        } else if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            setStatus("Нужно установить или обновить Health Connect.");
        } else {
            setStatus("Health Connect SDK недоступен на этом устройстве.");
        }
    }

    private void addLabel(LinearLayout root, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(13);
        label.setTextColor(0xFF526071);
        label.setPadding(0, dp(14), 0, dp(3));
        root.addView(label, matchWrap());
    }

    private void setStatus(String message) {
        if (statusText != null) statusText.setText(message);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
