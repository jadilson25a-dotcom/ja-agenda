package com.jadilson.jaagenda;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Escolhe o arquivo, mostra o que vai acontecer e só grava quando a pessoa confirma. */
public class ImportarActivity extends Activity {
    private static final int PEDIDO_ARQUIVO = 20;
    private static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;

    private List<Lista.Linha> linhas;
    private Uri arquivo;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_importar);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);

        if (estado == null) {
            modelo().setText(Negocio.modeloVencimento(this));
            pix().setText(Negocio.chavePix(this));
            ((RadioGroup) findViewById(R.id.app)).check(
                    WhatsApp.NORMAL.equals(Negocio.pacotePadrao(this)) ? R.id.appNormal : R.id.appBusiness);
        }

        findViewById(R.id.escolher).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PEDIDO_ARQUIVO);
                } catch (ActivityNotFoundException e) {
                    aviso("Não achei um app de arquivos neste celular.");
                }
            }
        });
        TextWatcher aoDigitar = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                mostrar();
            }
        };
        modelo().addTextChangedListener(aoDigitar);
        pix().addTextChangedListener(aoDigitar);
        ((RadioGroup) findViewById(R.id.app)).setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup g, int id) {
                mostrar();
            }
        });
        ((Switch) findViewById(R.id.automatico)).setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean marcado) {
                        mostrar();
                    }
                });
        findViewById(R.id.agendar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                agendar();
            }
        });
        if (estado != null && estado.getString("arquivo") != null) abrir(Uri.parse(estado.getString("arquivo")));
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        if (arquivo != null) estado.putString("arquivo", arquivo.toString());
    }

    @Override
    protected void onRestoreInstanceState(Bundle estado) {
        super.onRestoreInstanceState(estado);
        mostrar();
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != PEDIDO_ARQUIVO || resultado != RESULT_OK || dados == null || dados.getData() == null) return;
        abrir(dados.getData());
    }

    private EditText modelo() {
        return (EditText) findViewById(R.id.modelo);
    }

    private EditText pix() {
        return (EditText) findViewById(R.id.pix);
    }

    private String chave() {
        return pix().getText().toString().trim();
    }

    private void abrir(Uri uri) {
        linhas = null;
        arquivo = null;
        String erro = null;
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
            byte[] bytes = tudo.toByteArray();
            if (bytes.length > 1 && bytes[0] == 'P' && bytes[1] == 'K') {
                throw new IllegalArgumentException("Esse é um arquivo do Excel. Salve como CSV e escolha de novo.");
            }
            linhas = Lista.ler(Lista.decodificar(bytes));
            arquivo = uri;
        } catch (IllegalArgumentException e) {
            erro = e.getMessage();
        } catch (IOException e) {
            erro = "Não consegui ler o arquivo.";
        } catch (SecurityException e) {
            erro = "Não consegui ler o arquivo. Escolha de novo.";
        }
        mostrar();
        if (erro != null) ((TextView) findViewById(R.id.previa)).setText(erro);
    }

    private Negocio.Plano planejar() {
        return Negocio.planejar(this, linhas, modelo().getText().toString().trim(), chave(),
                ((RadioGroup) findViewById(R.id.app)).getCheckedRadioButtonId() == R.id.appNormal
                        ? WhatsApp.NORMAL : WhatsApp.BUSINESS,
                ((Switch) findViewById(R.id.automatico)).isChecked(), System.currentTimeMillis());
    }

    private void mostrar() {
        TextView previa = (TextView) findViewById(R.id.previa);
        Button agendar = (Button) findViewById(R.id.agendar);
        agendar.setVisibility(View.GONE);
        if (linhas == null) return;
        if (modelo().getText().toString().trim().isEmpty()) {
            previa.setText("Escreva a mensagem.");
            return;
        }
        if (modelo().getText().toString().contains("{pix}") && chave().isEmpty()) {
            previa.setText("Preencha a chave Pix.");
            return;
        }
        Negocio.Plano p = planejar();
        StringBuilder s = new StringBuilder();
        s.append("Linhas na lista: ").append(p.linhas);
        s.append("\nAvisos para agendar: ").append(p.novos.size());
        conta(s, "Clientes novos", p.clientesNovos);
        conta(s, "Sem telefone válido", p.semTelefone);
        conta(s, "Sem data de vencimento", p.semVencimento);
        conta(s, "Já vencidos (sem aviso)", p.vencidos);
        conta(s, "Vencem hoje, avise na mão", p.emCima);
        conta(s, "Já agendados ou repetidos", p.repetidos);
        conta(s, "Avisos antigos que saem (mudou a data)", p.removidos);
        conta(s, "Avisos já agendados com texto novo", p.atualizados);
        if (!p.novos.isEmpty()) {
            Agendamento a = p.novos.get(0);
            s.append("\n\nExemplo, para ").append(a.nome).append(" em ")
                    .append(android.text.format.DateFormat.format("dd/MM 'às' HH:mm", a.quando))
                    .append(":\n").append(a.mensagem);
        }
        previa.setText(s);
        if (p.novos.isEmpty() && p.removidos == 0 && p.clientesNovos == 0 && p.atualizados == 0) return;
        agendar.setText(p.novos.size() == 1 ? "Agendar 1 aviso"
                : p.novos.isEmpty() ? "Atualizar a lista" : "Agendar " + p.novos.size() + " avisos");
        agendar.setVisibility(View.VISIBLE);
    }

    private static void conta(StringBuilder s, String titulo, int n) {
        if (n > 0) s.append('\n').append(titulo).append(": ").append(n);
    }

    private void agendar() {
        if (linhas == null) return;
        // Calcula de novo na hora: a prévia pode ter ficado parada na tela.
        Negocio.Plano p = planejar();
        Negocio.importar(this, p);
        Negocio.lembrarModeloVencimento(this, modelo().getText().toString().trim());
        Negocio.lembrarChavePix(this, chave());
        Negocio.lembrarPacote(this, ((RadioGroup) findViewById(R.id.app)).getCheckedRadioButtonId()
                == R.id.appNormal ? WhatsApp.NORMAL : WhatsApp.BUSINESS);
        aviso(p.novos.size() == 1 ? "1 aviso agendado." : p.novos.size() + " avisos agendados.");
        finish();
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
    }
}
