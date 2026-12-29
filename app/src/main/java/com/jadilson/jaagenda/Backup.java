package com.jadilson.jaagenda;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Tudo o que o app guarda, num arquivo só, e de volta. */
public final class Backup {
    private static final String MARCA = "ja-agenda";
    private static final String[] TEXTOS = {"modeloVencimento", "chavePix", "pacote"};
    private static final String[] NUMEROS = {"lembrete", "horaAviso", "minutoAviso"};
    private static final String[] CONJUNTOS = {"avisos", "avisados"};
    /** Aviso que passou há pouco aparece como "não enviado"; mais antigo que isso, não. */
    private static final long RECENTE_MS = 7L * 86400000L;

    private Backup() {}

    private static SharedPreferences negocio(Context c) {
        return c.getApplicationContext().getSharedPreferences("negocio", Context.MODE_PRIVATE);
    }

    public static synchronized String exportar(Context c) throws JSONException {
        SharedPreferences p = negocio(c);
        JSONObject o = new JSONObject();
        o.put("app", MARCA);
        o.put("formato", 1);
        o.put("feitoEm", System.currentTimeMillis());
        o.put("clientes", new JSONArray(p.getString("clientes", "[]")));
        o.put("horarios", new JSONArray(p.getString("horarios", "[]")));
        JSONArray mensagens = new JSONArray();
        for (Agendamento a : Banco.todos(c)) mensagens.put(a.paraJson());
        o.put("mensagens", mensagens);
        o.put("pagamentos", new JSONArray(p.getString("pagamentos", "[]")));
        JSONObject ajustes = new JSONObject();
        for (String k : TEXTOS) if (p.contains(k)) ajustes.put(k, p.getString(k, ""));
        for (String k : NUMEROS) if (p.contains(k)) ajustes.put(k, p.getInt(k, 0));
        for (String k : CONJUNTOS) {
            ajustes.put(k, new JSONArray(p.getStringSet(k, new HashSet<String>())));
        }
        o.put("ajustes", ajustes);
        return o.toString();
    }

    public static class Conteudo {
        public long feitoEm;
        public int clientes;
        public int pendentes;
        JSONArray listaClientes;
        JSONArray listaHorarios;
        JSONObject ajustes;
        JSONArray pagamentos;  // null em backup feito antes da 0.9
        final List<Agendamento> mensagens = new ArrayList<Agendamento>();
    }

    /** Confere o arquivo inteiro antes de mexer em qualquer coisa. */
    public static Conteudo ler(String texto) {
        try {
            JSONObject o = new JSONObject(texto);
            if (!MARCA.equals(o.optString("app")) || o.optInt("formato") != 1) {
                throw new IllegalArgumentException("Esse arquivo não é um backup do JA Agenda.");
            }
            Conteudo k = new Conteudo();
            k.feitoEm = o.optLong("feitoEm");
            k.listaClientes = o.getJSONArray("clientes");
            k.listaHorarios = o.getJSONArray("horarios");
            k.ajustes = o.getJSONObject("ajustes");
            for (int i = 0; i < k.listaClientes.length(); i++) Cliente.deJson(k.listaClientes.getJSONObject(i));
            for (int i = 0; i < k.listaHorarios.length(); i++) Horario.deJson(k.listaHorarios.getJSONObject(i));
            JSONArray mensagens = o.getJSONArray("mensagens");
            for (int i = 0; i < mensagens.length(); i++) {
                Agendamento a = Agendamento.deJson(mensagens.getJSONObject(i));
                k.mensagens.add(a);
                if (a.situacao <= Agendamento.AGUARDANDO) k.pendentes++;
            }
            k.pagamentos = o.optJSONArray("pagamentos");
            for (int i = 0; k.pagamentos != null && i < k.pagamentos.length(); i++) {
                k.pagamentos.getJSONObject(i).getLong("quando");
                k.pagamentos.getJSONObject(i).getLong("centavos");
            }
            k.clientes = k.listaClientes.length();
            return k;
        } catch (JSONException e) {
            throw new IllegalArgumentException("Esse arquivo não é um backup do JA Agenda.");
        }
    }

    /**
     * Troca tudo o que está no app pelo backup. Nada que já passou da hora é enviado sozinho:
     * vira "não enviado" para a pessoa conferir, e o que se repete segue para a próxima vez.
     */
    public static synchronized void restaurar(Context c, Conteudo k, long agora) {
        Set<String> saem = new HashSet<String>();
        for (Agendamento a : Banco.todos(c)) {
            saem.add(a.id);
            Agendador.desmarcar(c, a.id);
            Avisos.apagar(c, a.id);
        }
        // Backup antigo não tem os pagamentos: os que estão no celular ficam.
        String pagos = k.pagamentos != null ? k.pagamentos.toString() : negocio(c).getString("pagamentos", "[]");
        SharedPreferences.Editor e = negocio(c).edit().clear();
        e.putString("pagamentos", pagos);
        e.putString("clientes", k.listaClientes.toString());
        e.putString("horarios", k.listaHorarios.toString());
        for (String n : TEXTOS) if (k.ajustes.has(n)) e.putString(n, k.ajustes.optString(n));
        for (String n : NUMEROS) if (k.ajustes.has(n)) e.putInt(n, k.ajustes.optInt(n));
        for (String n : CONJUNTOS) {
            Set<String> s = new HashSet<String>();
            JSONArray a = k.ajustes.optJSONArray(n);
            for (int i = 0; a != null && i < a.length(); i++) s.add(a.optString(i));
            e.putStringSet(n, s);
        }
        e.putBoolean("mensal", true).commit();

        List<Agendamento> entram = new ArrayList<Agendamento>();
        for (Agendamento a : k.mensagens) {
            boolean esperando = a.situacao == Agendamento.AGUARDANDO;
            boolean passou = a.situacao == Agendamento.PENDENTE && a.quando <= agora;
            if (!esperando && !passou) {
                entram.add(a);
                continue;
            }
            boolean repete = passou && a.repetir != Regras.UMA_VEZ;
            if (agora - a.quando <= RECENTE_MS) {
                Agendamento vez = a;
                if (repete) {
                    try {
                        vez = Agendamento.deJson(a.paraJson());
                    } catch (JSONException x) {
                        continue;
                    }
                    vez.id = null;
                    vez.repetir = Regras.UMA_VEZ;
                }
                vez.situacao = Agendamento.FALHOU;
                vez.detalhe = "Ficou para trás no backup. Pode já ter ido: confira antes de enviar.";
                entram.add(vez);
            }
            if (repete) {
                if (a.origem.startsWith("vence:")) Negocio.proximoMes(a, agora);
                else a.quando = Regras.proximaOcorrencia(a.base, a.repetir, agora);
                a.situacao = Agendamento.PENDENTE;
                a.detalhe = "";
                entram.add(a);
            }
        }
        Banco.trocar(c, saem, entram);
        for (Agendamento a : entram) {
            if (a.situacao == Agendamento.PENDENTE) Agendador.marcar(c, a);
        }
        Agendador.marcarDiaria(c);
    }
}
