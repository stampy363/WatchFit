package com.example.myapplication;

import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class PermissionsRationaleActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("WatchFit читает из Health Connect только показатели активности: шаги, пульс, SpO2, сон и тренировки. Данные нужны для отображения в WatchFit и передачи на настроенный API. WatchFit не записывает данные обратно в Health Connect.");
        text.setTextSize(16);
        text.setPadding(40, 40, 40, 40);
        setContentView(text);
    }
}
