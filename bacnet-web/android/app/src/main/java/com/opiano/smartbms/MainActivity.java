package com.opiano.smartbms;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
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

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        int topBarColor = Color.parseColor("#06122d");
        int navBarColor = Color.parseColor("#060e20");
        View decorView = getWindow().getDecorView();
        decorView.setBackgroundColor(topBarColor);
        getWindow().setStatusBarColor(topBarColor);
        getWindow().setNavigationBarColor(navBarColor);

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), decorView);
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        View webView = getBridge().getWebView();
        if (webView == null) {
            return;
        }

        // AppCompat의 FitWindowsLinearLayout(action_bar_root) 등이 fitsSystemWindows=true로
        // WindowInsets를 중간에 가로채지 못하도록 상위 뷰들의 fitsSystemWindows 해제
        ViewParent parent = webView.getParent();
        while (parent instanceof View && parent != decorView) {
            View parentView = (View) parent;
            parentView.setFitsSystemWindows(false);
            parentView.setBackgroundColor(topBarColor);
            parent = parentView.getParent();
        }

        // DecorView의 최상위 자식 뷰에서 인셋을 받아 WebView 마진으로 직접 반영
        View insetTarget = (decorView instanceof ViewGroup && ((ViewGroup) decorView).getChildCount() > 0)
            ? ((ViewGroup) decorView).getChildAt(0)
            : webView;

        ViewCompat.setOnApplyWindowInsetsListener(insetTarget, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            int top = systemBars.top;
            int bottom = Math.max(systemBars.bottom, ime.bottom);
            int left = systemBars.left;
            int right = systemBars.right;

            // 기기/테마 특성으로 top이 0으로 전달되는 경우 시스템 status_bar_height로 보정
            if (top == 0) {
                int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (resId > 0) {
                    top = getResources().getDimensionPixelSize(resId);
                }
            }

            ViewGroup.LayoutParams lp = webView.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.leftMargin != left || mlp.topMargin != top
                        || mlp.rightMargin != right || mlp.bottomMargin != bottom) {
                    mlp.leftMargin = left;
                    mlp.topMargin = top;
                    mlp.rightMargin = right;
                    mlp.bottomMargin = bottom;
                    webView.setLayoutParams(mlp);
                }
            }

            return WindowInsetsCompat.CONSUMED;
        });

        if (insetTarget.isAttachedToWindow()) {
            ViewCompat.requestApplyInsets(insetTarget);
        } else {
            insetTarget.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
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
