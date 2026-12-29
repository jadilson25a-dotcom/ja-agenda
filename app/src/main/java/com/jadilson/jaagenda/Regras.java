package com.jadilson.jaagenda;

import java.util.Calendar;

/** Regras puras (sem Android), para dar para testar no computador. */
public final class Regras {
    public static final int UMA_VEZ = 0;
    public static final int TODA_SEMANA = 1;
    public static final int TODO_MES = 2;
    public static final int TODO_ANO = 3;

    /** Atraso máximo para ainda enviar sozinho. Depois disso só avisa. */
    public static final long TOLERANCIA_MS = 15L * 60L * 1000L;

    private Regras() {}

    /**
     * Devolve o número no formato internacional só com dígitos (ex.: 5547999998888),
     * ou null se não parecer um telefone. Número sem "+" é tratado como brasileiro.
     */
    public static String normalizarTelefone(String bruto) {
        if (bruto == null) return null;
        String t = bruto.trim();
        boolean internacional = t.startsWith("+") || t.startsWith("00");
        String d = t.replaceAll("[^0-9]", "");
        if (t.startsWith("00")) d = d.substring(2);
        if (!internacional) {
            while (d.startsWith("0")) d = d.substring(1);
            // Ligação a cobrar/operadora não é tratada: 10 ou 11 dígitos = DDD + número.
            if (d.length() == 10 || d.length() == 11) d = "55" + d;
            else if (!(d.startsWith("55") && (d.length() == 12 || d.length() == 13))) return null;
        }
        return d.length() >= 8 && d.length() <= 15 ? d : null;
    }

    /**
     * Primeira ocorrência depois de "depoisDe", contada sempre a partir da data original,
     * para "dia 31" e "29/02" não irem encurtando com o tempo. -1 se não repete.
     */
    public static long proximaOcorrencia(long base, int repetir, long depoisDe) {
        int campo;
        if (repetir == TODA_SEMANA) campo = Calendar.WEEK_OF_YEAR;
        else if (repetir == TODO_MES) campo = Calendar.MONTH;
        else if (repetir == TODO_ANO) campo = Calendar.YEAR;
        else return -1;
        for (int k = 1; k < 6000; k++) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(base);
            c.add(campo, k);
            if (c.getTimeInMillis() > depoisDe) return c.getTimeInMillis();
        }
        return -1;
    }

    public static final int DIAS_SUMIDO = 30;

    /** Os dois horários se sobrepõem? Encostar um no outro pode. */
    public static boolean conflita(long inicioA, int minutosA, long inicioB, int minutosB) {
        return inicioA < inicioB + minutosB * 60000L && inicioB < inicioA + minutosA * 60000L;
    }

    /** Já veio, não tem nada marcado pela frente e faz 30 dias ou mais. */
    public static boolean sumido(long ultimaVisita, boolean temFuturo, long agora) {
        return ultimaVisita > 0 && !temFuturo && agora - ultimaVisita >= DIAS_SUMIDO * 86400000L;
    }

    /** "35", "35,50", "R$ 1.234,50" -> centavos. Vazio = 0. Inválido = -1. */
    public static long lerValor(String texto) {
        if (texto == null) return 0;
        String t = texto.replace("R$", "").replaceAll("\\s", "");
        if (t.isEmpty()) return 0;
        if (t.indexOf(',') >= 0) t = t.replace(".", "").replace(',', '.');
        else if (t.matches("\\d{1,3}(\\.\\d{3})+")) t = t.replace(".", "");
        if (!t.matches("\\d{1,9}(\\.\\d{1,2})?")) return -1;
        return new java.math.BigDecimal(t).movePointRight(2).longValue();
    }

    public static String formatarValor(long centavos) {
        java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.00",
                java.text.DecimalFormatSymbols.getInstance(new java.util.Locale("pt", "BR")));
        return "R$ " + f.format(new java.math.BigDecimal(centavos).movePointLeft(2));
    }

    /** Próximo aniversário às 9h depois de "agora". */
    public static long proximoAniversario(int dia, int mes, long agora) {
        return proximoAniversario(dia, mes, 9, 0, agora);
    }

    /** Próximo aniversário no horário escolhido. mes vai de 1 a 12. 29/02 vira 28/02 em ano comum. */
    public static long proximoAniversario(int dia, int mes, int hora, int minuto, long agora) {
        Calendar hoje = Calendar.getInstance();
        hoje.setTimeInMillis(agora);
        for (int ano = hoje.get(Calendar.YEAR); ; ano++) {
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(ano, mes - 1, 1, hora, minuto);
            c.set(Calendar.DAY_OF_MONTH, Math.min(dia, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
            if (c.getTimeInMillis() > agora) return c.getTimeInMillis();
        }
    }

    /** "05/03", "0503", "5.3" ou "5/3/1990" -> {dia, mês}; null se não for uma data. */
    public static int[] lerAniversario(String texto) {
        if (texto == null) return null;
        String t = texto.trim();
        // Só números: 0503 ou 05031990 (dia e mês sempre com 2 dígitos).
        if (t.matches("\\d{4}|\\d{6}|\\d{8}")) t = t.substring(0, 2) + "/" + t.substring(2, 4);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{1,2})\\s*[/.\\- ]\\s*(\\d{1,2})(\\s*[/.\\- ]\\s*\\d{2,4})?").matcher(t);
        if (!m.matches()) return null;
        int dia = Integer.parseInt(m.group(1)), mes = Integer.parseInt(m.group(2));
        int[] maximo = {31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
        if (mes < 1 || mes > 12 || dia < 1 || dia > maximo[mes - 1]) return null;
        return new int[]{dia, mes};
    }

    public static String primeiroNome(String nome) {
        String t = nome == null ? "" : nome.trim();
        int i = t.indexOf(' ');
        return i < 0 ? t : t.substring(0, i);
    }

    /** O campo do WhatsApp tem exatamente o texto agendado? Só então o app toca em enviar. */
    public static boolean textoBate(CharSequence campo, String mensagem) {
        if (campo == null || mensagem == null) return false;
        String a = limpar(campo.toString());
        return a.length() > 0 && a.equals(limpar(mensagem));
    }

    private static String limpar(String s) {
        return s.replace("\r\n", "\n").trim();
    }
}
