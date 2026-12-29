package com.jadilson.jaagenda;

import org.json.JSONException;
import org.json.JSONObject;

public class Agendamento {
    public static final int PENDENTE = 0;    // esperando o horário
    public static final int AGUARDANDO = 1;  // hora chegou, falta enviar
    public static final int ENVIADA = 2;
    public static final int ABERTA = 3;      // modo lembrete: conversa aberta com o texto
    public static final int FALHOU = 4;

    public String id;
    public String nome = "";
    public String telefone = "";
    public String pacote = WhatsApp.BUSINESS;
    public String mensagem = "";
    public long base;    // primeira data marcada
    public long quando;  // próxima (ou esta) data
    public int repetir = Regras.UMA_VEZ;
    public boolean automatico = true;
    public int situacao = PENDENTE;
    public String detalhe = "";
    /** De onde veio: "", "lembrete:<horário>" ou "niver:<cliente>". */
    public String origem = "";
    /** Aviso de vencimento: a data "aaaa-mm-dd" a que este aviso se refere. */
    public String vence = "";
    public int meses = 1;          // o aviso de vencimento se repete a cada tantos meses
    public String anterior = "";   // vencimento antes do "Renovou": lista velha não volta atrás
    public String usuario = "";    // guardados para poder trocar o texto de todos de uma vez
    public String horaVence = "";

    public JSONObject paraJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("nome", nome);
        o.put("telefone", telefone);
        o.put("pacote", pacote);
        o.put("mensagem", mensagem);
        o.put("base", base);
        o.put("quando", quando);
        o.put("repetir", repetir);
        o.put("automatico", automatico);
        o.put("situacao", situacao);
        o.put("detalhe", detalhe);
        o.put("origem", origem);
        o.put("vence", vence);
        o.put("meses", meses);
        o.put("anterior", anterior);
        o.put("usuario", usuario);
        o.put("horaVence", horaVence);
        return o;
    }

    public static Agendamento deJson(JSONObject o) throws JSONException {
        Agendamento a = new Agendamento();
        a.id = o.getString("id");
        a.nome = o.optString("nome");
        a.telefone = o.optString("telefone");
        a.pacote = o.optString("pacote", WhatsApp.BUSINESS);
        a.mensagem = o.optString("mensagem");
        a.base = o.optLong("base");
        a.quando = o.optLong("quando");
        a.repetir = o.optInt("repetir");
        a.automatico = o.optBoolean("automatico", true);
        a.situacao = o.optInt("situacao");
        a.detalhe = o.optString("detalhe");
        a.origem = o.optString("origem");
        a.vence = o.optString("vence");
        a.meses = Math.max(1, o.optInt("meses", 1));
        a.anterior = o.optString("anterior");
        a.usuario = o.optString("usuario");
        a.horaVence = o.optString("horaVence");
        return a;
    }
}
