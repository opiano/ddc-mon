package com.opiano.smartbms;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 모든 안드로이드 버전에서 일관되게 시스템바 인셋을 직접 처리
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        int barColor = Color.parseColor("#06122d");
        View decorView = getWindow().getDecorView();
        decorView.setBackgroundColor(barColor);
        getWindow().setStatusBarColor(barColor);
        getWindow().setNavigationBarColor(Color.parseColor("#060e20"));

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), decorView);
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        // 루트 컨텐츠 뷰에 상태바/노치/내비게이션바/키보드 높이만큼 직접 패딩 적용
        View contentView = findViewById(android.R.id.content);
        if (contentView != null) {
            contentView.setBackgroundColor(barColor);
            ViewCompat.setOnApplyWindowInsetsListener(contentView, (v, windowInsets) -> {
                Insets systemBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
                );
                Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
                int bottom = Math.max(systemBars.bottom, ime.bottom);
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            if (contentView.isAttachedToWindow()) {
                ViewCompat.requestApplyInsets(contentView);
            } else {
                contentView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                        v.removeOnAttachStateChangeListener(this);
                        ViewCompat.requestApplyInsets(v);
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {}
                });
            }
        }
    }
}
