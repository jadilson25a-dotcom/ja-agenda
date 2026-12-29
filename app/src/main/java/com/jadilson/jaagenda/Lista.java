package com.jadilson.jaagenda;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê a lista de clientes (CSV) e decide quando avisar o vencimento. Sem Android, para testar no computador. */
public final class Lista {
    public static final int DIAS_ANTES = 2;
    public static final int HORA = 9;
    public static final String TEXTO_PADRAO = "Olá querido(a) cliente *{nome}*,\n\n"
            + "Seu plano de *R$ {valor}* vence em:\n*{data}*\n\n"
            + "Seu usuário atual é *{usuario}*\n\n"
            + "Para renovar, a chave Pix é:\n\n"
            + "*Chave Pix*\n\n{pix}\n\n"
            + "Obrigado!";

    private Lista() {}

    public static class Linha {
        public String nome = "";
        public String telefone;  // só dígitos com 55; null se faltar ou estiver errado
        public int[] data;       // {ano, mês, dia}; null se faltar ou estiver errada
        public String valor = "";  // "25,00"; vazio se a lista não disser
        public String usuario = "";
        public String hora = "";   // "23:59"; vazio se o vencimento vier sem hora
    }

    /** UTF-8 ou, se não for, o padrão antigo do Excel no Windows. */
    public static String decodificar(byte[] bytes) {
        String t;
        try {
            t = Charset.forName("UTF-8").newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            t = new String(bytes, Charset.forName("windows-1252"));
        }
        return t.startsWith("\uFEFF") ? t.substring(1) : t;
    }

    /** Lança IllegalArgumentException com uma explicação quando o arquivo não serve. */
    public static List<Linha> ler(String texto) {
        List<List<String>> tabela = tabela(texto);
        if (tabela.isEmpty()) throw new IllegalArgumentException("O arquivo está vazio.");
        List<String> topo = tabela.get(0);
        int nome = coluna(topo, "nome", "cliente", "name", "usuario", "usuário", "username", "login");
        int fone = coluna(topo, "whatsapp", "telefone", "celular", "fone", "phone", "contato", "numero", "número");
        int venc = coluna(topo, "vencimento", "vence", "validade", "expira", "expiração", "expiracao",
                "expiration", "exp_date", "expiry");
        int valor = coluna(topo, "valor", "preço", "preco");
        int usuario = coluna(topo, "usuario", "usuário", "username", "login");
        int inicio = 1;
        if (fone < 0 && venc < 0) {
            // Sem cabeçalho: vale a ordem nome, telefone, vencimento.
            if (topo.size() < 3 || lerData(topo.get(2)) == null) {
                throw new IllegalArgumentException("A primeira linha precisa ter os títulos: nome, telefone, vencimento.");
            }
            nome = 0;
            fone = 1;
            venc = 2;
            inicio = 0;
        } else if (fone < 0) {
            throw new IllegalArgumentException("Não achei a coluna de telefone (ou WhatsApp).");
        } else if (venc < 0) {
            throw new IllegalArgumentException("Não achei a coluna de vencimento.");
        }
        List<Linha> r = new ArrayList<Linha>();
        for (int i = inicio; i < tabela.size(); i++) {
            List<String> campos = tabela.get(i);
            Linha l = new Linha();
            l.nome = campo(campos, nome);
            String bruto = campo(campos, fone);
            // Planilha às vezes transforma o número em "5,5E+12": aí os dígitos já se perderam.
            l.telefone = bruto.matches(".*[0-9][eE]\\+?[0-9].*") ? null : Regras.normalizarTelefone(bruto);
            l.data = lerData(campo(campos, venc));
            l.hora = lerHora(campo(campos, venc));
            l.usuario = campo(campos, usuario);
            long centavos = Regras.lerValor(campo(campos, valor));
            if (centavos > 0) l.valor = Regras.formatarValor(centavos).substring(3);  // sem o "R$ "
            r.add(l);
        }
        return r;
    }

    private static String campo(List<String> campos, int i) {
        return i >= 0 && i < campos.size() ? campos.get(i).trim() : "";
    }

    /** Primeiro um título igual, depois um que contenha o nome, na ordem de preferência. */
    private static int coluna(List<String> topo, String... nomes) {
        for (int passo = 0; passo < 2; passo++) {
            for (String n : nomes) {
                for (int i = 0; i < topo.size(); i++) {
                    String t = topo.get(i).trim().toLowerCase(new Locale("pt", "BR"));
                    if (passo == 0 ? t.equals(n) : t.contains(n)) return i;
                }
            }
        }
        return -1;
    }

    /** Separador ; , ou tabulação, com aspas. Linhas em branco são ignoradas. */
    static List<List<String>> tabela(String texto) {
        List<List<String>> r = new ArrayList<List<String>>();
        if (texto == null) return r;
        int fim = texto.indexOf('\n');
        String primeira = fim < 0 ? texto : texto.substring(0, fim);
        char sep = ';';
        int maior = 0;
        for (char c : new char[]{';', '\t', ','}) {
            int n = 0;
            for (int i = 0; i < primeira.length(); i++) if (primeira.charAt(i) == c) n++;
            if (n > maior) {
                maior = n;
                sep = c;
            }
        }
        List<String> linha = new ArrayList<String>();
        StringBuilder campo = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i <= texto.length(); i++) {
            char c = i < texto.length() ? texto.charAt(i) : '\n';
            if (aspas && i < texto.length()) {
                if (c != '"') campo.append(c);
                else if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') campo.append(texto.charAt(++i));
                else aspas = false;
            } else if (c == '"' && campo.toString().trim().isEmpty()) {
                campo.setLength(0);
                aspas = true;
            } else if (c == sep || c == '\n') {
                linha.add(campo.toString().replace("\r", ""));
                campo.setLength(0);
                if (c == '\n') {
                    for (String s : linha) {
                        if (!s.trim().isEmpty()) {
                            r.add(linha);
                            break;
                        }
                    }
                    linha = new ArrayList<String>();
                }
            } else {
                campo.append(c);
            }
        }
        return r;
    }

    /** O mesmo dia, k meses depois. Dia 31 vira o último dia nos meses curtos, sem ir encurtando. */
    public static int[] somarMeses(int[] data, int k) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(data[0], data[1] - 1, 1);
        c.add(Calendar.MONTH, k);
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                Math.min(data[2], c.getActualMaximum(Calendar.DAY_OF_MONTH))};
    }

    /** Quantos meses depois da primeira data cai "data"; -1 se não é um mês dessa sequência. */
    public static int mesesDepois(int[] primeira, int[] data) {
        int k = (data[0] - primeira[0]) * 12 + data[1] - primeira[1];
        return k >= 0 && somarMeses(primeira, k)[2] == data[2] ? k : -1;
    }

    /** DIAS_ANTES do vencimento, na mesma hora e minuto do aviso anterior. */
    public static long avisoNaHora(int[] vencimento, long anterior) {
        Calendar h = Calendar.getInstance();
        h.setTimeInMillis(anterior);
        Calendar c = as9(vencimento, -DIAS_ANTES);
        c.set(Calendar.HOUR_OF_DAY, h.get(Calendar.HOUR_OF_DAY));
        c.set(Calendar.MINUTE, h.get(Calendar.MINUTE));
        return c.getTimeInMillis();
    }

    /** "31/12/2026", "31/12/26" ou "2026-12-31", com ou sem hora. null se não for uma data. */
    public static int[] lerData(String texto) {
        if (texto == null) return null;
        String t = texto.trim();
        Matcher m = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})([ T].*)?").matcher(t);
        int ano, mes, dia;
        if (m.matches()) {
            ano = Integer.parseInt(m.group(1));
            mes = Integer.parseInt(m.group(2));
            dia = Integer.parseInt(m.group(3));
        } else {
            m = Pattern.compile("(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4}|\\d{2})([ ,T].*)?").matcher(t);
            if (!m.matches()) return null;
            dia = Integer.parseInt(m.group(1));
            mes = Integer.parseInt(m.group(2));
            ano = Integer.parseInt(m.group(3));
            if (ano < 100) ano += 2000;
        }
        if (ano < 2000 || ano > 2100 || mes < 1 || mes > 12 || dia < 1) return null;
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(ano, mes - 1, 1);
        if (dia > c.getActualMaximum(Calendar.DAY_OF_MONTH)) return null;
        return new int[]{ano, mes, dia};
    }

    /** A hora que vier junto da data ("31/12/2026 23:59:59" -> "23:59"), ou vazio. */
    static String lerHora(String texto) {
        Matcher m = Pattern.compile("[ ,T]+([01]?\\d|2[0-3]):([0-5]\\d)(:\\d\\d)?$").matcher(texto.trim());
        return m.find() ? (m.group(1).length() == 1 ? "0" : "") + m.group(1) + ":" + m.group(2) : "";
    }

    public static String chaveData(int[] d) {
        return String.format(Locale.US, "%04d-%02d-%02d", d[0], d[1], d[2]);
    }

    public static String dataBr(int[] d) {
        return String.format(Locale.US, "%02d/%02d/%04d", d[2], d[1], d[0]);
    }

    private static Calendar as9(int[] d, int somaDias) {
        return noDia(d, somaDias, HORA, 0);
    }

    private static Calendar noDia(int[] d, int somaDias, int hora, int minuto) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(d[0], d[1] - 1, d[2], hora, minuto);
        c.add(Calendar.DAY_OF_MONTH, somaDias);
        return c;
    }

    /** O dia do vencimento ainda não terminou? */
    public static boolean vigente(int[] data, long agora) {
        Calendar c = as9(data, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        return agora < c.getTimeInMillis();
    }

    /**
     * 2 dias antes, às 9h. Se essa hora já passou, as próximas 9h, desde que não seja depois
     * do vencimento. -1 se não dá mais tempo.
     */
    public static long quandoAvisar(int[] data, long agora) {
        return quandoAvisar(data, agora, HORA, 0);
    }

    /** A mesma regra, no horário escolhido para os avisos. */
    public static long quandoAvisar(int[] data, long agora, int hora, int minuto) {
        for (int antes = DIAS_ANTES; antes >= 0; antes--) {
            long t = noDia(data, -antes, hora, minuto).getTimeInMillis();
            if (t > agora) return t;
        }
        return -1;
    }

    /** "EVERSON luiz" -> "Everson": nome todo em maiúsculas parece grito na mensagem. */
    static String chamar(String nome) {
        String p = Regras.primeiroNome(nome);
        Locale br = new Locale("pt", "BR");
        if (p.length() > 2 && p.equals(p.toUpperCase(br))) p = p.charAt(0) + p.substring(1).toLowerCase(br);
        return p;
    }

    /**
     * O caminho de volta: dado o modelo e uma mensagem feita com ele, devolve o que entrou em
     * cada espaço (nome, valor, data com hora, usuário e Pix). null se a mensagem foi mudada na mão.
     */
    public static Linha extrair(String modelo, String mensagem, String[] pix) {
        for (int caso = 0; caso < 8; caso++) {
            String t = modelo;
            if ((caso & 1) != 0) t = t.replace(" *{nome}*", "").replace(", {nome}", "").replace(" {nome}", "");
            if ((caso & 2) != 0) {
                t = t.replace(" de *R$ {valor}*", "").replace(", no valor de R$ {valor}", "").replace(" de R$ {valor}", "");
            }
            if ((caso & 4) != 0) t = t.replace("Seu usuário atual é *{usuario}*\n\n", "");
            t = t.trim();
            Matcher onde = Pattern.compile("\\{(nome|valor|data|usuario|pix)\\}").matcher(t);
            StringBuilder regra = new StringBuilder();
            List<String> campos = new ArrayList<String>();
            int fim = 0;
            while (onde.find()) {
                regra.append(Pattern.quote(t.substring(fim, onde.start())));
                String c = onde.group(1);
                if (c.equals("valor")) regra.append("([0-9][0-9.]*,[0-9]{2})");
                else if (c.equals("data")) regra.append("(\\d{2}/\\d{2}/\\d{4}(?: às \\d{2}:\\d{2})?)");
                else regra.append("([^\n]*?)");
                campos.add(c);
                fim = onde.end();
            }
            regra.append(Pattern.quote(t.substring(fim)));
            Matcher m = Pattern.compile(regra.toString()).matcher(mensagem.trim());
            if (!m.matches()) continue;
            Linha l = new Linha();
            for (int i = 0; i < campos.size(); i++) {
                String valor = m.group(i + 1);
                String c = campos.get(i);
                if (c.equals("valor")) l.valor = valor;
                else if (c.equals("usuario")) l.usuario = valor;
                else if (c.equals("nome")) l.nome = valor;
                else if (c.equals("pix")) {
                    if (pix != null) pix[0] = valor;
                } else if (valor.length() > 10) {
                    l.hora = valor.substring(valor.length() - 5);
                }
            }
            return l;
        }
        return null;
    }

    /** Troca {nome}, {valor}, {data}, {usuario} e {pix}. O que a lista não disser sai da frase. */
    public static String montarTexto(String modelo, Linha l, String pix) {
        String primeiro = chamar(l.nome);
        String t = modelo;
        if (primeiro.isEmpty()) {
            t = t.replace(" *{nome}*", "").replace(", {nome}", "").replace(" {nome}", "");
        }
        if (l.valor.isEmpty()) {
            t = t.replace(" de *R$ {valor}*", "").replace(", no valor de R$ {valor}", "").replace(" de R$ {valor}", "");
        }
        if (l.usuario.isEmpty()) {
            t = t.replace("Seu usuário atual é *{usuario}*\n\n", "");
        }
        String data = dataBr(l.data) + (l.hora.isEmpty() ? "" : " às " + l.hora);
        return t.replace("{nome}", primeiro).replace("{valor}", l.valor).replace("{data}", data)
                .replace("{usuario}", l.usuario).replace("{pix}", pix).trim();
    }
}
