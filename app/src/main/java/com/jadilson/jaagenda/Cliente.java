package com.jadilson.jaagenda;

import org.json.JSONException;
import org.json.JSONObject;

public class Cliente {
    public String id;
    public String nome = "";
    public String telefone = "";
    public int dia;  // aniversário; 0 = não informado
    public int mes;
    public String obs = "";
    public String vencimento = "";  // do plano, "aaaa-mm-dd"; vazio = não informado
    public String valorPlano = "";
    public int plano = 1;  // de quantos em quantos meses paga: 1, 3 ou 6
    public boolean parabens;  // mandar parabéns sozinho todo ano
    public int horaParabens = 9;
    public int minutoParabens;
    public String textoParabens = "";
    public String pacote = WhatsApp.BUSINESS;

    public JSONObject paraJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("nome", nome);
        o.put("telefone", telefone);
        o.put("dia", dia);
        o.put("mes", mes);
        o.put("obs", obs);
        o.put("vencimento", vencimento);
        o.put("valorPlano", valorPlano);
        o.put("plano", plano);
        o.put("parabens", parabens);
        o.put("horaParabens", horaParabens);
        o.put("minutoParabens", minutoParabens);
        o.put("textoParabens", textoParabens);
        o.put("pacote", pacote);
        return o;
    }

    public static Cliente deJson(JSONObject o) throws JSONException {
        Cliente c = new Cliente();
        c.id = o.getString("id");
        c.nome = o.optString("nome");
        c.telefone = o.optString("telefone");
        c.dia = o.optInt("dia");
        c.mes = o.optInt("mes");
        c.obs = o.optString("obs");
        c.vencimento = o.optString("vencimento");
        c.valorPlano = o.optString("valorPlano");
        c.plano = Math.max(1, o.optInt("plano", 1));
        c.parabens = o.optBoolean("parabens");
        c.horaParabens = o.optInt("horaParabens", 9);  // cadastros antigos: 9h
        c.minutoParabens = o.optInt("minutoParabens");
        c.textoParabens = o.optString("textoParabens");
        c.pacote = o.optString("pacote", WhatsApp.BUSINESS);
        return c;
    }
}
