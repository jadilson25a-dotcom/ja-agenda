import com.jadilson.jaagenda.Lista;
import com.jadilson.jaagenda.Regras;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

public class RegrasTest {
    static int falhas, total;

    static void igual(String nome, Object esperado, Object obtido) {
        total++;
        if (esperado == null ? obtido != null : !esperado.equals(obtido)) {
            falhas++;
            System.out.println("FALHOU " + nome + ": esperado " + esperado + ", veio " + obtido);
        }
    }

    static long t(int a, int m, int d, int h) {
        return new GregorianCalendar(a, m - 1, d, h, 0).getTimeInMillis();
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        igual("celular com DDD", "5547999998888", Regras.normalizarTelefone("(47) 99999-8888"));
        igual("fixo com DDD", "554733334444", Regras.normalizarTelefone("47 3333-4444"));
        igual("com +55", "5547999998888", Regras.normalizarTelefone("+55 47 99999-8888"));
        igual("55 sem +", "5547999998888", Regras.normalizarTelefone("5547999998888"));
        igual("zero na frente", "5547999998888", Regras.normalizarTelefone("047999998888"));
        igual("DDD 55", "5555999998888", Regras.normalizarTelefone("55 99999-8888"));
        igual("estrangeiro", "351912345678", Regras.normalizarTelefone("+351 912 345 678"));
        igual("sem DDD", null, Regras.normalizarTelefone("99999-8888"));
        igual("vazio", null, Regras.normalizarTelefone(""));
        igual("nulo", null, Regras.normalizarTelefone(null));

        long base = t(2026, 1, 31, 9);
        igual("uma vez", -1L, Regras.proximaOcorrencia(base, Regras.UMA_VEZ, base));
        igual("semana", t(2026, 2, 7, 9), Regras.proximaOcorrencia(base, Regras.TODA_SEMANA, base));
        igual("mês curto", t(2026, 2, 28, 9), Regras.proximaOcorrencia(base, Regras.TODO_MES, base));
        igual("volta pro 31", t(2026, 3, 31, 9), Regras.proximaOcorrencia(base, Regras.TODO_MES, t(2026, 2, 28, 9)));
        long niver = t(2028, 2, 29, 8);
        igual("29/02 ano comum", t(2029, 2, 28, 8), Regras.proximaOcorrencia(niver, Regras.TODO_ANO, niver));
        igual("29/02 bissexto", t(2032, 2, 29, 8), Regras.proximaOcorrencia(niver, Regras.TODO_ANO, t(2031, 3, 1, 0)));
        igual("atrasado pula", t(2029, 12, 25, 9), Regras.proximaOcorrencia(t(2026, 12, 25, 9), Regras.TODO_ANO, t(2029, 1, 1, 0)));

        igual("texto igual", true, Regras.textoBate("Oi!\n", "Oi!"));
        igual("texto diferente", false, Regras.textoBate("Oi! rascunho", "Oi!"));
        igual("campo vazio", false, Regras.textoBate("", ""));
        igual("campo nulo", false, Regras.textoBate(null, "Oi"));

        long nove = t(2026, 1, 10, 9);
        igual("sobrepõe", true, Regras.conflita(nove, 60, nove + 30 * 60000, 60));
        igual("encosta pode", false, Regras.conflita(nove, 60, nove + 60 * 60000, 60));
        igual("mesmo horário", true, Regras.conflita(nove, 30, nove, 30));
        igual("dentro de outro", true, Regras.conflita(nove, 120, nove + 30 * 60000, 15));
        igual("sumido 30 dias", true, Regras.sumido(nove, false, nove + 30L * 86400000));
        igual("29 dias não", false, Regras.sumido(nove, false, nove + 29L * 86400000));
        igual("tem marcado", false, Regras.sumido(nove, true, nove + 90L * 86400000));
        igual("nunca veio", false, Regras.sumido(0, false, nove));
        igual("valor inteiro", 3500L, Regras.lerValor("35"));
        igual("valor com vírgula", 3550L, Regras.lerValor("35,5"));
        igual("valor com milhar", 123450L, Regras.lerValor("R$ 1.234,50"));
        igual("milhar sem centavos", 100000L, Regras.lerValor("1.000"));
        igual("ponto decimal", 3550L, Regras.lerValor("35.50"));
        igual("valor vazio", 0L, Regras.lerValor(""));
        igual("valor errado", -1L, Regras.lerValor("12,345"));
        igual("formata", "R$ 1.234,50", Regras.formatarValor(123450));
        igual("aniversário futuro", t(2026, 3, 25, 9), Regras.proximoAniversario(25, 3, t(2026, 1, 1, 0)));
        igual("aniversário passado", t(2027, 3, 25, 9), Regras.proximoAniversario(25, 3, t(2026, 4, 1, 0)));
        igual("aniversário 14h30", t(2026, 3, 25, 14) + 30 * 60000L,
                Regras.proximoAniversario(25, 3, 14, 30, t(2026, 1, 1, 0)));
        igual("aniversário hoje, mais tarde", t(2026, 3, 25, 18),
                Regras.proximoAniversario(25, 3, 18, 0, t(2026, 3, 25, 10)));
        igual("nasceu 29/02", t(2027, 2, 28, 9), Regras.proximoAniversario(29, 2, t(2027, 1, 1, 0)));
        igual("lê 5/3/1990", 3, Regras.lerAniversario("5/3/1990")[1]);
        igual("31/04 não existe", null, Regras.lerAniversario("31/04"));
        igual("texto solto", null, Regras.lerAniversario("março"));
        igual("sem barra, dia", 12, Regras.lerAniversario("1212")[0]);
        igual("sem barra, mês", 3, Regras.lerAniversario("2503")[1]);
        igual("sem barra com ano", 3, Regras.lerAniversario("25031990")[1]);
        igual("com ponto", 3, Regras.lerAniversario("25.03")[1]);
        igual("só o dia", null, Regras.lerAniversario("12"));
        igual("3104 não existe", null, Regras.lerAniversario("3104"));
        igual("primeiro nome", "Ana", Regras.primeiroNome(" Ana Maria "));

        // ---- lista de vencimentos ----
        java.util.List<Lista.Linha> l = Lista.ler("Nome;WhatsApp;Vencimento\r\nAna Maria;(47) 99999-8888;31/01/2027\r\n\r\n\"Silva; Jo\";;2027-02-10 23:59\r\nBia;5,54799E+12;abc\r\n");
        igual("linhas", 3, l.size());
        igual("nome", "Ana Maria", l.get(0).nome);
        igual("fone", "5547999998888", l.get(0).telefone);
        igual("data br", "2027-01-31", Lista.chaveData(l.get(0).data));
        igual("aspas com separador", "Silva; Jo", l.get(1).nome);
        igual("sem telefone", null, l.get(1).telefone);
        igual("data iso com hora", "2027-02-10", Lista.chaveData(l.get(1).data));
        igual("número estragado pela planilha", null, l.get(2).telefone);
        igual("data ruim", null, l.get(2).data);
        l = Lista.ler("usuario,data de vencimento,celular,cliente\njoao1,05/03/27,47988887777,João\n");
        igual("prefere cliente", "João", l.get(0).nome);
        igual("ordem trocada", "5547988887777", l.get(0).telefone);
        igual("ano curto", "2027-03-05", Lista.chaveData(l.get(0).data));
        igual("sem cabeçalho", 1, Lista.ler("Ana\t47999998888\t01/02/2027").size());
        String erro = "";
        try { Lista.ler("Nome;Telefone\nAna;47999998888"); } catch (IllegalArgumentException e) { erro = e.getMessage(); }
        igual("falta vencimento", "Não achei a coluna de vencimento.", erro);
        igual("31/02 não existe", null, Lista.lerData("31/02/2027"));
        igual("excel antigo", "João", Lista.decodificar(new byte[]{'J', 'o', (byte) 0xE3, 'o'}));
        int[] v = {2027, 1, 10};
        igual("2 dias antes", t(2027, 1, 8, 9), Lista.quandoAvisar(v, t(2027, 1, 1, 12)));
        igual("passou, próximas 9h", t(2027, 1, 9, 9), Lista.quandoAvisar(v, t(2027, 1, 8, 12)));
        igual("vence hoje cedo", t(2027, 1, 10, 9), Lista.quandoAvisar(v, t(2027, 1, 10, 8)));
        igual("vence hoje tarde", -1L, Lista.quandoAvisar(v, t(2027, 1, 10, 10)));
        igual("hoje ainda vale", true, Lista.vigente(v, t(2027, 1, 10, 23)));
        igual("ontem não", false, Lista.vigente(v, t(2027, 1, 11, 0)));
        Lista.Linha x = Lista.ler("nome;telefone;vencimento;valor;usuario\nANA MARIA;47999998888;10/01/2027 23:59:59;25;123").get(0);
        String m = Lista.montarTexto(Lista.TEXTO_PADRAO, x, "CHAVE-TESTE");
        igual("nome", true, m.startsWith("Olá querido(a) cliente *Ana*,"));
        igual("valor e data", true, m.contains("Seu plano de *R$ 25,00* vence em:\n*10/01/2027 às 23:59*"));
        igual("usuario e pix", true, m.contains("*123*") && m.contains("*Chave Pix*\n\nCHAVE-TESTE\n"));
        igual("nada sobrou", false, m.contains("{"));
        x = Lista.ler("nome;telefone;vencimento\n;47999998888;10/01/2027").get(0);
        m = Lista.montarTexto(Lista.TEXTO_PADRAO, x, "CHAVE-TESTE");
        igual("sem nome, valor, hora, usuario", true, m.startsWith("Olá querido(a) cliente,") && m.contains("Seu plano vence em:\n*10/01/2027*") && !m.contains("usuário atual"));
        igual("coluna valor", "25,00", Lista.ler("nome;telefone;vencimento;valor\nA;47999998888;01/02/2027;25").get(0).valor);

        int[] d31 = {2027, 1, 31};
        igual("mês curto", "2027-02-28", Lista.chaveData(Lista.somarMeses(d31, 1)));
        igual("volta ao 31", "2027-03-31", Lista.chaveData(Lista.somarMeses(d31, 2)));
        igual("vira o ano", "2028-01-31", Lista.chaveData(Lista.somarMeses(d31, 12)));
        igual("é da sequência", 1, Lista.mesesDepois(d31, new int[]{2027, 2, 28}));
        igual("não é", -1, Lista.mesesDepois(d31, new int[]{2027, 2, 27}));
        igual("2 dias antes na mesma hora", t(2027, 2, 26, 9), Lista.avisoNaHora(new int[]{2027, 2, 28}, t(2027, 1, 29, 9)));

        String[] pix = {""};
        x = Lista.ler("nome;telefone;vencimento;valor;usuario\nANA MARIA;47999998888;10/01/2027 23:59:59;25;123").get(0);
        Lista.Linha volta = Lista.extrair(Lista.TEXTO_PADRAO, Lista.montarTexto(Lista.TEXTO_PADRAO, x, "CHAVE-TESTE"), pix);
        igual("extrai tudo", "Ana|25,00|123|23:59|CHAVE-TESTE",
                volta.nome + "|" + volta.valor + "|" + volta.usuario + "|" + volta.hora + "|" + pix[0]);
        x = Lista.ler("nome;telefone;vencimento\n;47999998888;10/01/2027").get(0);
        volta = Lista.extrair(Lista.TEXTO_PADRAO, Lista.montarTexto(Lista.TEXTO_PADRAO, x, "CHAVE-TESTE"), pix);
        igual("extrai sem nome, valor e usuário", "|||", volta.nome + "|" + volta.valor + "|" + volta.usuario + "|" + volta.hora);
        igual("texto mudado na mão", null, Lista.extrair(Lista.TEXTO_PADRAO, "Oi, me chama.", pix));
        igual("9h continua o padrão", t(2027, 1, 8, 9), Lista.quandoAvisar(new int[]{2027, 1, 10}, t(2027, 1, 1, 8)));
        igual("horário escolhido", t(2027, 1, 8, 14), Lista.quandoAvisar(new int[]{2027, 1, 10}, t(2027, 1, 1, 8), 14, 0));

        System.out.println((total - falhas) + "/" + total + " ok");
        if (falhas > 0) System.exit(1);
    }
}
