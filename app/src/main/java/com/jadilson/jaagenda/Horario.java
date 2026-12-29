package com.jadilson.jaagenda;

import org.json.JSONException;
import org.json.JSONObject;

/** Um horário marcado na agenda. */
public class Horario {
    public static final int MARCADO = 0;
    public static final int CONFIRMADO = 1;
    public static final int ATENDIDO = 2;
    public static final int FALTOU = 3;
    public static final int CANCELADO = 4;

    public String id;
    public String clienteId = "";
    public String nome = "";      // cópia, para o resumo continuar certo se o cliente sair
    public String telefone = "";
    public long inicio;
    public int minutos = 60;
    public String servico = "";
    public long valor;            // centavos
    public int situacao = MARCADO;
    public int lembreteMin;       // 0 = sem lembrete automático
    public String pacote = WhatsApp.BUSINESS;

    public long fim() {
        return inicio + minutos * 60000L;
    }

    /** Cancelado ou falta não seguram o horário. */
    public boolean ocupa() {
        return situacao != CANCELADO && situacao != FALTOU;
    }

    public JSONObject paraJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("clienteId", clienteId);
        o.put("nome", nome);
        o.put("telefone", telefone);
        o.put("inicio", inicio);
        o.put("minutos", minutos);
        o.put("servico", servico);
        o.put("valor", valor);
        o.put("situacao", situacao);
        o.put("lembreteMin", lembreteMin);
        o.put("pacote", pacote);
        return o;
    }

    public static Horario deJson(JSONObject o) throws JSONException {
        Horario h = new Horario();
        h.id = o.getString("id");
        h.clienteId = o.optString("clienteId");
        h.nome = o.optString("nome");
        h.telefone = o.optString("telefone");
        h.inicio = o.optLong("inicio");
        h.minutos = o.optInt("minutos", 60);
        h.servico = o.optString("servico");
        h.valor = o.optLong("valor");
        h.situacao = o.optInt("situacao");
        h.lembreteMin = o.optInt("lembreteMin");
        h.pacote = o.optString("pacote", WhatsApp.BUSINESS);
        return h;
    }
}
