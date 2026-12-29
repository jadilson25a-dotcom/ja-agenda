package com.jadilson.jaagenda;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Guarda os agendamentos só no celular. */
public final class Banco {
    private static final String ARQUIVO = "agenda";
    private static final String CHAVE = "itens";
    private static final int MAX_HISTORICO = 200;

    private Banco() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE);
    }

    public static synchronized List<Agendamento> todos(Context c) {
        List<Agendamento> lista = new ArrayList<Agendamento>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(CHAVE, "[]"));
            for (int i = 0; i < arr.length(); i++) lista.add(Agendamento.deJson(arr.getJSONObject(i)));
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "lista corrompida", e);
        }
        return lista;
    }

    public static synchronized Agendamento buscar(Context c, String id) {
        for (Agendamento a : todos(c)) if (a.id.equals(id)) return a;
        return null;
    }

    public static synchronized void salvar(Context c, Agendamento novo) {
        if (novo.id == null) novo.id = UUID.randomUUID().toString();
        List<Agendamento> lista = todos(c);
        boolean achou = false;
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).id.equals(novo.id)) {
                lista.set(i, novo);
                achou = true;
                break;
            }
        }
        if (!achou) lista.add(novo);
        gravar(c, lista);
    }

    public static synchronized void excluir(Context c, String id) {
        List<Agendamento> lista = todos(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (lista.get(i).id.equals(id)) lista.remove(i);
        gravar(c, lista);
    }

    public static synchronized void situacao(Context c, String id, int situacao, String detalhe) {
        Agendamento a = buscar(c, id);
        if (a == null) return;
        a.situacao = situacao;
        a.detalhe = detalhe == null ? "" : detalhe;
        salvar(c, a);
    }

    /** Grava de uma vez o resultado de uma importação (centenas de itens). */
    public static synchronized void trocar(Context c, java.util.Set<String> tirar, List<Agendamento> novos) {
        List<Agendamento> lista = todos(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (tirar.contains(lista.get(i).id)) lista.remove(i);
        for (Agendamento a : novos) {
            if (a.id == null) a.id = UUID.randomUUID().toString();
            lista.add(a);
        }
        gravar(c, lista);
    }

    private static void gravar(Context c, List<Agendamento> lista) {
        int feitas = 0;
        for (Agendamento a : lista) if (a.situacao >= Agendamento.ENVIADA) feitas++;
        for (int i = 0; i < lista.size() && feitas > MAX_HISTORICO; i++) {
            if (lista.get(i).situacao >= Agendamento.ENVIADA) {
                lista.remove(i--);
                feitas--;
            }
        }
        try {
            JSONArray arr = new JSONArray();
            for (Agendamento a : lista) arr.put(a.paraJson());
            prefs(c).edit().putString(CHAVE, arr.toString()).commit();
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "não gravou", e);
        }
    }
}
