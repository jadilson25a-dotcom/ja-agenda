package com.jadilson.jaagenda;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** No Android 15+ a tela vai até as bordas; aqui o conteúdo foge das barras e do teclado. */
final class Telas {
    private Telas() {}

    static void ajustar(Activity tela, View raiz, final View topo, boolean fundoClaroNoTopo) {
        if (Build.VERSION.SDK_INT < 35) return;
        int flags = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (fundoClaroNoTopo) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        tela.getWindow().getDecorView().setSystemUiVisibility(flags);
        final int topoBase = topo.getPaddingTop();
        raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                topo.setPadding(topo.getPaddingLeft(), topoBase + i.top, topo.getPaddingRight(),
                        topo.getPaddingBottom());
                v.setPadding(i.left, v.getPaddingTop(), i.right, i.bottom);
                return insets;
            }
        });
    }
}
