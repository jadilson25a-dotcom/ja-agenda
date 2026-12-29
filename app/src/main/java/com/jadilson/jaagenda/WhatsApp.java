package com.jadilson.jaagenda;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

public final class WhatsApp {
    public static final String NORMAL = "com.whatsapp";
    public static final String BUSINESS = "com.whatsapp.w4b";

    private WhatsApp() {}

    public static String nome(String pacote) {
        return NORMAL.equals(pacote) ? "WhatsApp" : "WhatsApp Business";
    }

    public static boolean instalado(Context c, String pacote) {
        try {
            c.getPackageManager().getPackageInfo(pacote, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Abre a conversa com o texto já escrito. Não envia nada. */
    public static Intent conversa(Agendamento a) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone="
                + a.telefone + "&text=" + Uri.encode(a.mensagem)));
        i.setPackage(a.pacote);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return i;
    }
}
