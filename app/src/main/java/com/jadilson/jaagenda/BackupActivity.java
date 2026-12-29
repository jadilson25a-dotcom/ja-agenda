package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Salva tudo num arquivo que a pessoa escolhe, e traz de volta. */
public class BackupActivity extends Activity {
    private static final int PEDIDO_SALVAR = 30;
    private static final int PEDIDO_ABRIR = 31;
    private static final int TAMANHO_MAXIMO = 8 * 1024 * 1024;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_backup);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);
        findViewById(R.id.salvar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                escolher(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "ja-agenda-backup-" + hoje + ".json"), PEDIDO_SALVAR);
            }
        });
        findViewById(R.id.restaurar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                escolher(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), PEDIDO_ABRIR);
            }
        });
    }

    private void escolher(Intent i, int pedido) {
        try {
            startActivityForResult(i, pedido);
        } catch (ActivityNotFoundException e) {
            dizer("Não achei um app de arquivos neste celular.");
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (resultado != RESULT_OK || dados == null || dados.getData() == null) return;
        if (pedido == PEDIDO_SALVAR) salvar(dados.getData());
        else if (pedido == PEDIDO_ABRIR) abrir(dados.getData());
    }

    private void dizer(String texto) {
        ((TextView) findViewById(R.id.estado)).setText(texto);
    }

    private void salvar(Uri uri) {
        try {
            byte[] bytes = Backup.exportar(this).getBytes("UTF-8");
            OutputStream saida = getContentResolver().openOutputStream(uri, "wt");
            if (saida == null) throw new IOException("sem arquivo");
            try {
                saida.write(bytes);
            } finally {
                saida.close();
            }
            dizer("Backup salvo: " + Negocio.clientes(this).size() + " clientes.");
        } catch (IOException e) {
            dizer("Não consegui salvar. Escolha outro lugar.");
        } catch (SecurityException e) {
            dizer("Não consegui salvar. Escolha outro lugar.");
        } catch (JSONException e) {
            dizer("Não consegui montar o backup.");
        }
    }

    private void abrir(Uri uri) {
        final Backup.Conteudo conteudo;
        try {
            InputStream entrada = getContentResolver().openInputStream(uri);
            if (entrada == null) throw new IOException("sem arquivo");
            ByteArrayOutputStream tudo = new ByteArrayOutputStream();
            try {
                byte[] bloco = new byte[8192];
                for (int n; (n = entrada.read(bloco)) > 0; ) {
                    tudo.write(bloco, 0, n);
                    if (tudo.size() > TAMANHO_MAXIMO) throw new IllegalArgumentException("Arquivo grande demais.");
                }
            } finally {
                entrada.close();
            }
            conteudo = Backup.ler(new String(tudo.toByteArray(), "UTF-8"));
        } catch (IllegalArgumentException e) {
            dizer(e.getMessage());
            return;
        } catch (IOException e) {
            dizer("Não consegui ler o arquivo.");
            return;
        } catch (SecurityException e) {
            dizer("Não consegui ler o arquivo. Escolha de novo.");
            return;
        }
        String quando = new SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.US).format(new Date(conteudo.feitoEm));
        new AlertDialog.Builder(this)
                .setTitle("Restaurar este backup?")
                .setMessage("Feito em " + quando + ": " + conteudo.clientes + " clientes e " + conteudo.pendentes
                        + " mensagens pendentes.\n\nTudo o que está no app agora será trocado por ele.")
                .setPositiveButton("Restaurar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Backup.restaurar(BackupActivity.this, conteudo, System.currentTimeMillis());
                        Toast.makeText(BackupActivity.this, "Backup restaurado.", Toast.LENGTH_LONG).show();
                        finish();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
