package com.jadilson.jaagenda;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Clientes, horários e o que acontece em volta deles. Tudo fica no celular. */
public final class Negocio {
    private Negocio() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("negocio", Context.MODE_PRIVATE);
    }

    // ---------------- clientes ----------------

    public static synchronized List<Cliente> clientes(Context c) {
        List<Cliente> lista = new ArrayList<Cliente>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("clientes", "[]"));
            for (int i = 0; i < a.length(); i++) lista.add(Cliente.deJson(a.getJSONObject(i)));
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "clientes", e);
        }
        Collections.sort(lista, new Comparator<Cliente>() {
            @Override
            public int compare(Cliente x, Cliente y) {
                return x.nome.compareToIgnoreCase(y.nome);
            }
        });
        return lista;
    }

    public static Cliente cliente(Context c, String id) {
        for (Cliente x : clientes(c)) if (x.id.equals(id)) return x;
        return null;
    }

    private static void gravarClientes(Context c, List<Cliente> lista) {
        try {
            JSONArray a = new JSONArray();
            for (Cliente x : lista) a.put(x.paraJson());
            prefs(c).edit().putString("clientes", a.toString()).commit();
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "clientes", e);
        }
    }

    public static synchronized void salvarCliente(Context c, Cliente novo) {
        if (novo.id == null) novo.id = UUID.randomUUID().toString();
        Cliente antes = cliente(c, novo.id);
        List<Cliente> lista = clientes(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (lista.get(i).id.equals(novo.id)) lista.remove(i);
        lista.add(novo);
        gravarClientes(c, lista);

        boolean mudou = antes == null || antes.parabens != novo.parabens || antes.dia != novo.dia
                || antes.mes != novo.mes || antes.horaParabens != novo.horaParabens
                || antes.minutoParabens != novo.minutoParabens || !antes.telefone.equals(novo.telefone)
                || !antes.nome.equals(novo.nome) || !antes.pacote.equals(novo.pacote)
                || !antes.textoParabens.equals(novo.textoParabens);
        if (antes != null && (!antes.nome.equals(novo.nome) || !antes.telefone.equals(novo.telefone))) {
            // Os horários que ainda vão acontecer (e seus lembretes) seguem o cadastro novo.
            long agora = System.currentTimeMillis();
            for (Horario h : horarios(c)) {
                if (h.clienteId.equals(novo.id) && h.inicio > agora) {
                    h.nome = novo.nome;
                    h.telefone = novo.telefone;
                    salvarHorario(c, h);
                }
            }
        }
        boolean semParabens = novo.parabens && !temMensagem(c, "niver:" + novo.id);
        if (!mudou && !semParabens) return;
        tirarMensagens(c, "niver:" + novo.id);
        if (novo.parabens && novo.dia > 0) {
            Agendamento a = new Agendamento();
            a.nome = novo.nome;
            a.telefone = novo.telefone;
            a.pacote = novo.pacote;
            a.mensagem = novo.textoParabens.isEmpty() ? textoParabens(novo.nome) : novo.textoParabens;
            a.repetir = Regras.TODO_ANO;
            a.base = a.quando = Regras.proximoAniversario(novo.dia, novo.mes,
                    novo.horaParabens, novo.minutoParabens, System.currentTimeMillis());
            a.origem = "niver:" + novo.id;
            Banco.salvar(c, a);
            Agendador.marcar(c, a);
        }
    }

    /** Tira o cliente e os horários que ainda não aconteceram. O passado fica no resumo. */
    public static synchronized void excluirCliente(Context c, String id) {
        long agora = System.currentTimeMillis();
        for (Horario h : horarios(c)) {
            if (h.clienteId.equals(id) && h.inicio > agora) excluirHorario(c, h.id);
        }
        tirarMensagens(c, "niver:" + id);
        Cliente saindo = cliente(c, id);
        if (saindo != null) tirarAvisosDeVencimento(c, saindo);
        List<Cliente> lista = clientes(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (lista.get(i).id.equals(id)) lista.remove(i);
        gravarClientes(c, lista);
    }

    /** Remove as mensagens ainda pendentes dessa origem. O histórico fica. */
    private static void tirarMensagens(Context c, String origem) {
        for (Agendamento a : Banco.todos(c)) {
            if (a.origem.equals(origem) && a.situacao <= Agendamento.AGUARDANDO) {
                Agendador.desmarcar(c, a.id);
                Avisos.apagar(c, a.id);
                Banco.excluir(c, a.id);
            }
        }
    }

    // ---------------- vencimentos (lista importada) ----------------

    private static final long INTERVALO_MS = 2 * 60000L;  // entre um aviso e outro no mesmo dia

    public static class Plano {
        public int linhas;
        public int semTelefone;
        public int semVencimento;
        public int vencidos;     // o dia já passou
        public int emCima;       // vence hoje e as 9h já passaram
        public int repetidos;    // já agendados antes, ou o mesmo número e data duas vezes
        public int removidos;    // avisos antigos de quem mudou de data
        public int clientesNovos;
        public int atualizados;  // já agendados cujo texto mudou
        final List<Agendamento> mudados = new ArrayList<Agendamento>();
        public final List<Agendamento> novos = new ArrayList<Agendamento>();
        final java.util.Set<String> tirar = new java.util.HashSet<String>();
        List<Cliente> clientes;
        java.util.Set<String> chaves;
    }

    private static String minusculo(String s) {
        return s.trim().toLowerCase(new java.util.Locale("pt", "BR"));
    }

    private static String chaveDoVencimento(Lista.Linha l) {
        return l.telefone + "|" + Lista.chaveData(l.data) + "|" + minusculo(l.nome);
    }

    /** origem = "vence:telefone|primeira data|nome". */
    private static String[] partes(Agendamento a) {
        return a.origem.substring("vence:".length()).split("\\|", 3);
    }

    private static int[] venceDe(Agendamento a) {
        return Lista.lerData(a.vence.isEmpty() ? partes(a)[1] : a.vence);
    }

    /** A data da lista é deste aviso ou de um mês que ele já passou? */
    private static boolean mesmaSerie(Agendamento a, int[] data) {
        int[] primeira = Lista.lerData(partes(a)[1]);
        int k = Lista.mesesDepois(primeira, data);
        return k >= 0 && k <= Lista.mesesDepois(primeira, venceDe(a));
    }

    /** Leva o aviso para o primeiro mês seguinte cujo aviso cai depois de "depoisDe". */
    static void proximoMes(Agendamento a, long depoisDe) {
        int[] primeira = Lista.lerData(partes(a)[1]);
        int[] atual = venceDe(a);
        int k = Lista.mesesDepois(primeira, atual);
        int[] novo;
        long quando;
        do {
            k += a.meses;
            novo = Lista.somarMeses(primeira, k);
            quando = Lista.avisoNaHora(novo, a.quando);
        } while (quando <= depoisDe);
        a.mensagem = a.mensagem.replace(Lista.dataBr(atual), Lista.dataBr(novo));
        a.vence = Lista.chaveData(novo);
        a.base = a.quando = quando;
    }

    /** Uma vez, depois de atualizar: os avisos da versão anterior (uma vez só) passam a ser mensais. */
    static synchronized void passarParaMensal(Context c) {
        if (prefs(c).getBoolean("mensal", false)) return;
        prefs(c).edit().putBoolean("mensal", true).commit();
        for (Agendamento a : Banco.todos(c)) {
            if (!a.origem.startsWith("vence:") || a.repetir != Regras.UMA_VEZ) continue;
            a.vence = Lista.chaveData(venceDe(a));
            a.repetir = Regras.TODO_MES;
            if (a.situacao != Agendamento.PENDENTE) {
                // Este já saiu (ou está esperando o toque): fica como está e nasce o do mês que vem.
                a.id = null;
                a.situacao = Agendamento.PENDENTE;
                a.detalhe = "";
                proximoMes(a, System.currentTimeMillis());
            }
            Banco.salvar(c, a);
            Agendador.marcar(c, a);
        }
    }

    /** Calcula o que a importação faria, sem gravar nada. */
    public static synchronized Plano planejar(Context c, List<Lista.Linha> linhas, String modelo, String pix,
            String pacote, boolean automatico, long agora) {
        Plano p = new Plano();
        p.linhas = linhas.size();
        p.clientes = clientes(c);
        p.chaves = new java.util.HashSet<String>(prefs(c).getStringSet("avisos", new java.util.HashSet<String>()));

        // O que o arquivo diz de cada número. Número com alguma data ilegível não perde aviso antigo.
        java.util.Map<String, List<int[]>> noArquivo = new java.util.HashMap<String, List<int[]>>();
        java.util.Set<String> comDuvida = new java.util.HashSet<String>();
        java.util.Set<String> telefones = new java.util.HashSet<String>();
        java.util.Map<String, java.util.Set<String>> nomesDoNumero =
                new java.util.HashMap<String, java.util.Set<String>>();
        for (Lista.Linha l : linhas) {
            if (l.telefone == null) continue;
            telefones.add(l.telefone);
            if (l.data == null) comDuvida.add(l.telefone);
            else {
                String quem = l.telefone + "|" + minusculo(l.nome);
                if (!noArquivo.containsKey(quem)) noArquivo.put(quem, new ArrayList<int[]>());
                noArquivo.get(quem).add(l.data);
            }
            if (!nomesDoNumero.containsKey(l.telefone)) {
                nomesDoNumero.put(l.telefone, new java.util.HashSet<String>());
            }
            nomesDoNumero.get(l.telefone).add(minusculo(l.nome));
        }

        int hora = horaAviso(c), minuto = minutoAviso(c);
        java.util.Set<Long> ocupados = new java.util.HashSet<Long>();
        java.util.Map<String, String> renovadoAte = new java.util.HashMap<String, String>();
        java.util.Map<String, List<Agendamento>> pendentes = new java.util.HashMap<String, List<Agendamento>>();
        for (Agendamento a : Banco.todos(c)) {
            if (!a.origem.startsWith("vence:") || a.situacao > Agendamento.AGUARDANDO) continue;
            String quem = a.telefone + "|" + partes(a)[2];
            boolean continua = false;
            if (!a.anterior.isEmpty()) renovadoAte.put(quem, a.anterior);
            if (noArquivo.containsKey(quem)) {
                for (int[] d : noArquivo.get(quem)) {
                    continua |= mesmaSerie(a, d)
                            || (!a.anterior.isEmpty() && Lista.chaveData(d).compareTo(a.anterior) <= 0);
                }
            }
            boolean mudou = telefones.contains(a.telefone) && !comDuvida.contains(a.telefone) && !continua;
            if (mudou) {
                p.tirar.add(a.id);
                p.chaves.remove(a.origem.substring("vence:".length()));
                p.removidos++;
            } else {
                ocupados.add(a.quando);
                if (a.situacao == Agendamento.PENDENTE) {
                    if (!pendentes.containsKey(quem)) pendentes.put(quem, new ArrayList<Agendamento>());
                    pendentes.get(quem).add(a);
                }
            }
        }

        java.util.Map<String, Cliente> porTelefone = new java.util.HashMap<String, Cliente>();
        java.util.Map<String, Cliente> porNome = new java.util.HashMap<String, Cliente>();
        for (Cliente x : p.clientes) {
            porTelefone.put(x.telefone, x);
            porNome.put(x.telefone + "|" + minusculo(x.nome), x);
        }
        java.util.Map<String, String> proximo = new java.util.HashMap<String, String>();

        for (Lista.Linha l : linhas) {
            if (l.telefone == null) {
                p.semTelefone++;
                continue;
            }
            if (l.data == null) {
                p.semVencimento++;
                continue;
            }
            String data = Lista.chaveData(l.data);
            String ate = renovadoAte.get(l.telefone + "|" + minusculo(l.nome));
            if (ate != null && data.compareTo(ate) <= 0) {  // a lista é de antes do "Renovou"
                p.repetidos++;
                continue;
            }
            boolean vigente = Lista.vigente(l.data, agora);
            // Dois clientes podem dividir um número: vale o nome. Com um nome só, vale o número.
            Cliente x = porNome.get(l.telefone + "|" + minusculo(l.nome));
            if (x == null && nomesDoNumero.get(l.telefone).size() == 1) x = porTelefone.get(l.telefone);
            if (x == null) {
                x = new Cliente();
                x.id = UUID.randomUUID().toString();
                x.nome = l.nome.isEmpty() ? "+" + l.telefone : l.nome;
                x.telefone = l.telefone;
                x.pacote = pacote;
                x.vencimento = data;
                porTelefone.put(x.telefone, x);
                porNome.put(x.telefone + "|" + minusculo(l.nome), x);
                p.clientes.add(x);
                p.clientesNovos++;
            }
            // Com mais de uma data para o mesmo número, o cadastro mostra a próxima a vencer.
            String atual = proximo.get(x.id);
            if (atual == null || (vigente && (data.compareTo(atual) < 0 || !Lista.vigente(Lista.lerData(atual), agora)))
                    || (!vigente && !Lista.vigente(Lista.lerData(atual), agora) && data.compareTo(atual) > 0)) {
                proximo.put(x.id, data);
                x.vencimento = data;
                x.valorPlano = l.valor.isEmpty() ? "" : "R$ " + l.valor;
            }
            String chave = chaveDoVencimento(l);
            // Já tem um aviso esperando para este cliente e este vencimento?
            Agendamento antigo = null;
            List<Agendamento> esperando = pendentes.get(l.telefone + "|" + minusculo(l.nome));
            if (esperando != null) {
                for (int i = 0; i < esperando.size() && antigo == null; i++) {
                    if (mesmaSerie(esperando.get(i), l.data)) antigo = esperando.remove(i);
                }
            }
            if (antigo != null) {
                // Mudou o texto, o valor ou a chave Pix: o aviso que ainda não saiu acompanha.
                p.chaves.add(chave);
                Lista.Linha doMes = new Lista.Linha();
                doMes.nome = l.nome;
                doMes.valor = l.valor;
                doMes.usuario = l.usuario;
                doMes.hora = l.hora;
                doMes.data = venceDe(antigo);
                String texto = Lista.montarTexto(modelo, doMes, pix);
                if (!antigo.mensagem.equals(texto) || !antigo.pacote.equals(pacote)
                        || antigo.automatico != automatico) {
                    antigo.mensagem = texto;
                    antigo.pacote = pacote;
                    antigo.automatico = automatico;
                    antigo.usuario = l.usuario;
                    antigo.horaVence = l.hora;
                    p.mudados.add(antigo);
                    p.atualizados++;
                } else {
                    p.repetidos++;
                }
                continue;
            }
            if (!vigente) {
                p.vencidos++;
                continue;
            }
            if (p.chaves.contains(chave)) {
                p.repetidos++;
                continue;
            }
            Agendamento a = new Agendamento();
            a.nome = l.nome.isEmpty() ? x.nome : l.nome;
            a.telefone = l.telefone;
            a.pacote = pacote;
            a.mensagem = Lista.montarTexto(modelo, l, pix);
            a.automatico = automatico;
            a.repetir = Regras.TODO_MES;
            a.origem = "vence:" + chave;
            a.vence = data;
            a.meses = x.plano;
            a.usuario = l.usuario;
            a.horaVence = l.hora;
            long quando = Lista.quandoAvisar(l.data, agora, hora, minuto);
            if (quando < 0) {
                // Vence hoje e as 9h já passaram: este mês é na mão; o do mês que vem já fica marcado.
                p.emCima++;
                a.quando = Lista.avisoNaHora(l.data, Lista.quandoAvisar(l.data, 0, hora, minuto));
                proximoMes(a, agora);
                quando = a.quando;
            }
            while (ocupados.contains(quando)) quando += INTERVALO_MS;
            ocupados.add(quando);
            a.base = a.quando = quando;
            p.novos.add(a);
            p.chaves.add(chave);
        }
        return p;
    }

    public static synchronized void importar(Context c, Plano p) {
        for (String id : p.tirar) {
            Agendador.desmarcar(c, id);
            Avisos.apagar(c, id);
        }
        List<Agendamento> entram = new ArrayList<Agendamento>(p.novos);
        java.util.Set<String> saem = new java.util.HashSet<String>(p.tirar);
        for (Agendamento a : p.mudados) {
            saem.add(a.id);
            entram.add(a);
        }
        Banco.trocar(c, saem, entram);
        for (Agendamento a : entram) Agendador.marcar(c, a);
        gravarClientes(c, p.clientes);
        prefs(c).edit().putStringSet("avisos", p.chaves).commit();
    }

    private static void tirarAvisosDeVencimento(Context c, Cliente saindo) {
        String telefone = saindo.telefone;
        boolean dividido = false;
        for (Cliente x : clientes(c)) dividido |= !x.id.equals(saindo.id) && x.telefone.equals(telefone);
        // Com o número dividido, sai só o que é do nome deste cliente.
        String fim = dividido ? "|" + minusculo(saindo.nome) : "";
        java.util.Set<String> chaves = new java.util.HashSet<String>(
                prefs(c).getStringSet("avisos", new java.util.HashSet<String>()));
        for (Agendamento a : Banco.todos(c)) {
            if (a.origem.startsWith("vence:" + telefone + "|") && a.origem.endsWith(fim)
                    && a.situacao <= Agendamento.AGUARDANDO) {
                Agendador.desmarcar(c, a.id);
                Avisos.apagar(c, a.id);
                Banco.excluir(c, a.id);
            }
        }
        for (java.util.Iterator<String> i = chaves.iterator(); i.hasNext(); ) {
            String k = i.next();
            if (k.startsWith(telefone + "|") && k.endsWith(fim)) i.remove();
        }
        prefs(c).edit().putStringSet("avisos", chaves).commit();
    }

    // ---------------- renovação ----------------

    public static int horaAviso(Context c) {
        return prefs(c).getInt("horaAviso", Lista.HORA);
    }

    public static int minutoAviso(Context c) {
        return prefs(c).getInt("minutoAviso", 0);
    }

    /** Próximo vencimento de quem pagou: conta do vencimento atual ou, se já passou, de hoje. */
    public static int[] novoVencimento(Cliente x, int meses, long agora) {
        int[] atual = Lista.lerData(x.vencimento);
        if (atual == null || !Lista.vigente(atual, agora)) {
            Calendar h = Calendar.getInstance();
            h.setTimeInMillis(agora);
            atual = new int[]{h.get(Calendar.YEAR), h.get(Calendar.MONTH) + 1, h.get(Calendar.DAY_OF_MONTH)};
        }
        return Lista.somarMeses(atual, meses);
    }

    /** Os avisos de vencimento que são deste cliente (com o número dividido, só os do nome dele). */
    private static List<Agendamento> avisosDe(Context c, Cliente x) {
        boolean dividido = false;
        for (Cliente y : clientes(c)) dividido |= !y.id.equals(x.id) && y.telefone.equals(x.telefone);
        String fim = dividido ? "|" + minusculo(x.nome) : "";
        List<Agendamento> r = new ArrayList<Agendamento>();
        for (Agendamento a : Banco.todos(c)) {
            if (a.origem.startsWith("vence:" + x.telefone + "|") && a.origem.endsWith(fim)) r.add(a);
        }
        return r;
    }

    private static int preferencia(Agendamento a) {
        if (a.situacao == Agendamento.PENDENTE) return a.repetir == Regras.TODO_MES ? 3 : 2;
        return a.situacao == Agendamento.AGUARDANDO ? 1 : 0;
    }

    // ---------------- dinheiro das renovações ----------------

    /** Como o "Renovou" entra no Resumo. */
    public static final int SOMAR_SE_AVANCA = 0;  // só mudar para uma data anterior não é pagamento
    public static final int CORRIGIR_HOJE = 1;    // troca o valor do que já foi anotado hoje
    public static final int SOMAR = 2;            // é outro pagamento no mesmo dia

    private static JSONArray pagamentos(Context c) {
        try {
            return new JSONArray(prefs(c).getString("pagamentos", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static boolean mesmoDia(long x, long y) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(x);
        b.setTimeInMillis(y);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** O último pagamento anotado hoje para o cliente, ou null. "de" é o vencimento que ele tinha antes. */
    public static org.json.JSONObject pagamentoDeHoje(Context c, String clienteId, long agora) {
        JSONArray a = pagamentos(c);
        for (int i = a.length() - 1; i >= 0; i--) {
            org.json.JSONObject o = a.optJSONObject(i);
            if (o != null && clienteId.equals(o.optString("cliente")) && mesmoDia(o.optLong("quando"), agora)) return o;
        }
        return null;
    }

    private static void anotarPagamento(Context c, Cliente x, long centavos, int[] antes, int[] data, int modo,
            long agora) {
        JSONArray a = pagamentos(c);
        try {
            if (modo == CORRIGIR_HOJE) {
                for (int i = a.length() - 1; i >= 0; i--) {
                    org.json.JSONObject o = a.getJSONObject(i);
                    if (!x.id.equals(o.optString("cliente")) || !mesmoDia(o.optLong("quando"), agora)) continue;
                    o.put("centavos", centavos);
                    prefs(c).edit().putString("pagamentos", a.toString()).commit();
                    return;
                }
            }
            if (modo != SOMAR && antes != null && Lista.chaveData(data).compareTo(Lista.chaveData(antes)) <= 0) return;
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("cliente", x.id);
            o.put("nome", x.nome);
            o.put("quando", agora);
            o.put("centavos", centavos);
            o.put("de", antes == null ? "" : Lista.chaveData(antes));
            a.put(o);
            prefs(c).edit().putString("pagamentos", a.toString()).commit();
        } catch (JSONException e) {
            // Os dados são todos simples; não há o que recusar aqui.
        }
    }

    /**
     * Botão "Renovou": troca o vencimento, o plano e o valor e refaz o aviso. "data" é o novo
     * vencimento; "valor" vem como "25,00" (vazio mantém). Devolve null se deu certo, ou o motivo.
     */
    public static synchronized String renovar(Context c, String clienteId, int meses, int[] data, String valor,
            long agora) {
        return renovar(c, clienteId, meses, data, valor, agora, SOMAR_SE_AVANCA);
    }

    public static synchronized String renovar(Context c, String clienteId, int meses, int[] data, String valor,
            long agora, int modo) {
        Cliente x = cliente(c, clienteId);
        if (x == null) return "Cliente não encontrado.";
        int[] atual = Lista.lerData(x.vencimento);
        if (modo == CORRIGIR_HOJE) {  // conta de novo a partir do vencimento de antes do toque errado
            org.json.JSONObject hoje = pagamentoDeHoje(c, clienteId, agora);
            if (hoje != null && Lista.lerData(hoje.optString("de")) != null) atual = Lista.lerData(hoje.optString("de"));
        }
        String antigoValor = x.valorPlano.startsWith("R$ ") ? x.valorPlano.substring(3) : x.valorPlano;
        String novoValor = antigoValor;
        if (valor != null && !valor.trim().isEmpty()) {
            long centavos = Regras.lerValor(valor);
            if (centavos <= 0) return "Confira o valor.";
            novoValor = Regras.formatarValor(centavos).substring(3);
        }
        List<Agendamento> meus = avisosDe(c, x);
        Agendamento base = null;
        for (Agendamento a : meus) if (base == null || preferencia(a) >= preferencia(base)) base = a;

        Agendamento novo;
        try {
            if (base != null) {
                novo = Agendamento.deJson(base.paraJson());
                novo.mensagem = novo.mensagem.replace(Lista.dataBr(venceDe(base)), Lista.dataBr(data));
                if (!antigoValor.isEmpty()) {
                    novo.mensagem = novo.mensagem.replace("R$ " + antigoValor, "R$ " + novoValor);
                }
            } else {
                String modelo = modeloVencimento(c);
                if (modelo.contains("{pix}") && chavePix(c).isEmpty()) {
                    return "Preencha a chave Pix em \"Importar lista de vencimentos\" primeiro.";
                }
                Lista.Linha l = new Lista.Linha();
                l.nome = x.nome;
                l.valor = novoValor;
                l.data = data;
                novo = new Agendamento();
                novo.nome = x.nome;
                novo.pacote = x.pacote;
                novo.mensagem = Lista.montarTexto(modelo, l, chavePix(c));
            }
        } catch (JSONException e) {
            return "Não consegui refazer o aviso.";
        }
        String chaveData = Lista.chaveData(data);
        String chave = x.telefone + "|" + chaveData + "|" + minusculo(base != null ? partes(base)[2] : x.nome);
        novo.id = null;
        novo.telefone = x.telefone;
        novo.origem = "vence:" + chave;
        novo.vence = chaveData;
        novo.anterior = atual != null && chaveData.compareTo(Lista.chaveData(atual)) > 0
                ? Lista.chaveData(atual) : "";
        novo.meses = meses;
        novo.repetir = Regras.TODO_MES;
        novo.situacao = Agendamento.PENDENTE;
        novo.detalhe = "";

        java.util.Set<String> saem = new java.util.HashSet<String>();
        for (Agendamento a : meus) if (a.situacao <= Agendamento.AGUARDANDO) saem.add(a.id);
        java.util.Set<Long> ocupados = new java.util.HashSet<Long>();
        for (Agendamento a : Banco.todos(c)) {
            if (!saem.contains(a.id) && a.situacao == Agendamento.PENDENTE) ocupados.add(a.quando);
        }
        long quando = Lista.quandoAvisar(data, agora, horaAviso(c), minutoAviso(c));
        List<Agendamento> entram = new ArrayList<Agendamento>();
        if (quando < 0) {  // a data escolhida é hoje ou já passou: o próximo aviso é o do outro período
            novo.quando = Lista.avisoNaHora(data, Lista.quandoAvisar(data, 0, horaAviso(c), minutoAviso(c)));
            proximoMes(novo, agora);
            quando = novo.quando;
        }
        while (ocupados.contains(quando)) quando += INTERVALO_MS;
        novo.base = novo.quando = quando;
        entram.add(novo);

        for (String id : saem) {
            Agendador.desmarcar(c, id);
            Avisos.apagar(c, id);
        }
        Banco.trocar(c, saem, entram);
        Agendador.marcar(c, novo);

        java.util.Set<String> chaves = new java.util.HashSet<String>(
                prefs(c).getStringSet("avisos", new java.util.HashSet<String>()));
        chaves.add(chave);
        List<Cliente> lista = clientes(c);
        for (Cliente y : lista) {
            if (!y.id.equals(x.id)) continue;
            y.vencimento = chaveData;
            y.plano = meses;
            y.valorPlano = novoValor.isEmpty() ? "" : "R$ " + novoValor;
        }
        gravarClientes(c, lista);
        prefs(c).edit().putStringSet("avisos", chaves).commit();
        anotarPagamento(c, x, Math.max(0, Regras.lerValor(novoValor)), atual, data, modo, agora);
        return null;
    }

    // ---------------- mudar todos os avisos ----------------

    public static class Mudanca {
        public final List<Agendamento> avisos = new ArrayList<Agendamento>();
        public int textoProprio;  // editados na mão: o texto fica, só o horário muda
    }

    /** Calcula o novo texto e horário de todos os avisos de vencimento pendentes, sem gravar. */
    public static synchronized Mudanca planejarMudanca(Context c, String modelo, String pix, int hora, int minuto,
            long agora) {
        Mudanca m = new Mudanca();
        java.util.Set<Long> ocupados = new java.util.HashSet<Long>();
        List<Agendamento> todos = Banco.todos(c);
        for (Agendamento a : todos) {
            if (a.situacao != Agendamento.PENDENTE) continue;
            if (a.origem.startsWith("vence:")) m.avisos.add(a);
            else ocupados.add(a.quando);
        }
        Collections.sort(m.avisos, new Comparator<Agendamento>() {
            @Override
            public int compare(Agendamento x, Agendamento y) {
                return Long.compare(x.quando, y.quando);
            }
        });
        List<Cliente> clientes = clientes(c);
        for (Agendamento a : m.avisos) {
            String[] pixDele = {""};
            Lista.Linha l = Lista.extrair(modeloVencimento(c), a.mensagem, pixDele);
            if (l == null) l = Lista.extrair(Lista.TEXTO_PADRAO, a.mensagem, pixDele);
            if (l == null) {
                m.textoProprio++;
            } else {
                if (l.usuario.isEmpty()) l.usuario = a.usuario;
                if (l.hora.isEmpty()) l.hora = a.horaVence;
                if (l.valor.isEmpty()) {
                    for (Cliente x : clientes) {
                        if (x.telefone.equals(a.telefone) && x.valorPlano.startsWith("R$ ")) {
                            l.valor = x.valorPlano.substring(3);
                        }
                    }
                }
                l.nome = a.nome.startsWith("+") ? "" : a.nome;
                l.data = venceDe(a);
                a.usuario = l.usuario;
                a.horaVence = l.hora;
                a.mensagem = Lista.montarTexto(modelo, l, pix.isEmpty() ? pixDele[0] : pix);
            }
            Calendar d = Calendar.getInstance();
            d.setTimeInMillis(a.quando);
            d.set(Calendar.HOUR_OF_DAY, hora);
            d.set(Calendar.MINUTE, minuto);
            d.set(Calendar.SECOND, 0);
            d.set(Calendar.MILLISECOND, 0);
            // Horário que já passou hoje não dispara na hora: fica para o dia seguinte.
            while (d.getTimeInMillis() <= agora + INTERVALO_MS) d.add(Calendar.DAY_OF_MONTH, 1);
            long quando = d.getTimeInMillis();
            while (ocupados.contains(quando)) quando += INTERVALO_MS;
            ocupados.add(quando);
            a.base = a.quando = quando;
        }
        return m;
    }

    public static synchronized Mudanca mudarAvisos(Context c, String modelo, String pix, int hora, int minuto,
            long agora) {
        Mudanca m = planejarMudanca(c, modelo, pix, hora, minuto, agora);
        java.util.Set<String> ids = new java.util.HashSet<String>();
        for (Agendamento a : m.avisos) ids.add(a.id);
        Banco.trocar(c, ids, m.avisos);
        for (Agendamento a : m.avisos) Agendador.marcar(c, a);
        prefs(c).edit().putString("modeloVencimento", modelo).putString("chavePix", pix)
                .putInt("horaAviso", hora).putInt("minutoAviso", minuto).commit();
        return m;
    }

    public static String modeloVencimento(Context c) {
        return prefs(c).getString("modeloVencimento", Lista.TEXTO_PADRAO);
    }

    /** A chave Pix fica só no celular; é a pessoa que digita. */
    public static String chavePix(Context c) {
        return prefs(c).getString("chavePix", "");
    }

    public static void lembrarChavePix(Context c, String chave) {
        prefs(c).edit().putString("chavePix", chave).commit();
    }

    public static void lembrarModeloVencimento(Context c, String modelo) {
        prefs(c).edit().putString("modeloVencimento", modelo).commit();
    }

    // ---------------- horários ----------------

    public static synchronized List<Horario> horarios(Context c) {
        List<Horario> lista = new ArrayList<Horario>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("horarios", "[]"));
            for (int i = 0; i < a.length(); i++) lista.add(Horario.deJson(a.getJSONObject(i)));
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "horários", e);
        }
        Collections.sort(lista, new Comparator<Horario>() {
            @Override
            public int compare(Horario x, Horario y) {
                return Long.compare(x.inicio, y.inicio);
            }
        });
        return lista;
    }

    public static Horario horario(Context c, String id) {
        for (Horario h : horarios(c)) if (h.id.equals(id)) return h;
        return null;
    }

    private static void gravarHorarios(Context c, List<Horario> lista) {
        try {
            JSONArray a = new JSONArray();
            for (Horario h : lista) a.put(h.paraJson());
            prefs(c).edit().putString("horarios", a.toString()).commit();
        } catch (JSONException e) {
            android.util.Log.e("JAAgenda", "horários", e);
        }
    }

    /** O horário que já ocupa esse intervalo, ou null se está livre. */
    public static Horario conflito(Context c, Horario novo) {
        if (!novo.ocupa()) return null;
        for (Horario h : horarios(c)) {
            if (h.id.equals(novo.id) || !h.ocupa()) continue;
            if (Regras.conflita(novo.inicio, novo.minutos, h.inicio, h.minutos)) return h;
        }
        return null;
    }

    /** Grava o horário e cuida do lembrete. Devolve o horário em conflito (e não grava) ou null. */
    public static synchronized Horario salvarHorario(Context c, Horario novo) {
        Horario antes = novo.id == null ? null : horario(c, novo.id);
        // Só confere sobreposição quando o intervalo muda ou volta a ocupar.
        boolean conferir = antes == null || antes.inicio != novo.inicio || antes.minutos != novo.minutos
                || (!antes.ocupa() && novo.ocupa());
        if (conferir) {
            Horario outro = conflito(c, novo);
            if (outro != null) return outro;
        }
        if (novo.id == null) novo.id = UUID.randomUUID().toString();
        List<Horario> lista = horarios(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (lista.get(i).id.equals(novo.id)) lista.remove(i);
        lista.add(novo);
        gravarHorarios(c, lista);

        String origem = "lembrete:" + novo.id;
        boolean ativo = novo.situacao == Horario.MARCADO || novo.situacao == Horario.CONFIRMADO;
        boolean mudou = antes == null || antes.inicio != novo.inicio || antes.lembreteMin != novo.lembreteMin
                || !antes.telefone.equals(novo.telefone) || !antes.nome.equals(novo.nome)
                || !antes.pacote.equals(novo.pacote)
                || (antes.situacao != Horario.MARCADO && antes.situacao != Horario.CONFIRMADO);
        if (!ativo) {
            tirarMensagens(c, origem);
        } else if (mudou) {
            tirarMensagens(c, origem);
            long quando = novo.inicio - novo.lembreteMin * 60000L;
            if (novo.lembreteMin > 0 && quando > System.currentTimeMillis()) {
                Agendamento a = new Agendamento();
                a.nome = novo.nome;
                a.telefone = novo.telefone;
                a.pacote = novo.pacote;
                a.mensagem = textoLembrete(novo);
                a.base = a.quando = quando;
                a.origem = origem;
                Banco.salvar(c, a);
                Agendador.marcar(c, a);
            }
        }
        return null;
    }

    public static synchronized void excluirHorario(Context c, String id) {
        tirarMensagens(c, "lembrete:" + id);
        List<Horario> lista = horarios(c);
        for (int i = lista.size() - 1; i >= 0; i--) if (lista.get(i).id.equals(id)) lista.remove(i);
        gravarHorarios(c, lista);
    }

    public static boolean temLembrete(Context c, String horarioId) {
        return temMensagem(c, "lembrete:" + horarioId);
    }

    private static boolean temMensagem(Context c, String origem) {
        for (Agendamento a : Banco.todos(c)) {
            if (a.origem.equals(origem) && a.situacao == Agendamento.PENDENTE) return true;
        }
        return false;
    }

    /** Última escolha de lembrete, em minutos antes. Começa sem lembrete automático. */
    public static int lembretePadrao(Context c) {
        return prefs(c).getInt("lembrete", 0);
    }

    public static void lembrarLembrete(Context c, int minutos) {
        prefs(c).edit().putInt("lembrete", minutos).commit();
    }

    // ---------------- textos prontos ----------------

    public static String textoLembrete(Horario h) {
        java.util.Date d = new java.util.Date(h.inicio);
        return "Oi, " + Regras.primeiroNome(h.nome) + "! Passando para lembrar do nosso horário dia "
                + android.text.format.DateFormat.format("dd/MM", d) + " às "
                + android.text.format.DateFormat.format("HH:mm", d)
                + ". Pode confirmar presença? Responda SIM ou NÃO.";
    }

    public static String textoParabens(String nome) {
        return "Feliz aniversário, " + Regras.primeiroNome(nome) + "! Muita saúde e felicidade.";
    }

    public static String textoSumido(String nome) {
        return "Oi, " + Regras.primeiroNome(nome)
                + ", tudo bem? Faz um tempinho que a gente não se vê. Quer marcar um horário?";
    }

    /** Abre a conversa com o texto escrito; quem envia é a pessoa. */
    public static boolean abrirConversa(Context c, String pacote, String telefone, String texto) {
        Agendamento a = new Agendamento();
        a.pacote = pacote;
        a.telefone = telefone;
        a.mensagem = texto;
        if (!WhatsApp.instalado(c, pacote)) return false;
        try {
            c.startActivity(WhatsApp.conversa(a));
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            return false;
        }
    }

    // ---------------- sumidos e resumo ----------------

    /** Último horário que já passou (sem contar falta e cancelado). 0 se nunca veio. */
    public static long ultimaVisita(List<Horario> horarios, String clienteId, long agora) {
        long ultima = 0;
        for (Horario h : horarios) {
            if (h.clienteId.equals(clienteId) && h.ocupa() && h.inicio <= agora) ultima = Math.max(ultima, h.inicio);
        }
        return ultima;
    }

    public static List<Cliente> sumidos(Context c, long agora) {
        List<Horario> horarios = horarios(c);
        List<Cliente> r = new ArrayList<Cliente>();
        for (Cliente x : clientes(c)) {
            boolean futuro = false;
            for (Horario h : horarios) {
                if (h.clienteId.equals(x.id) && h.ocupa() && h.inicio > agora) futuro = true;
            }
            if (Regras.sumido(ultimaVisita(horarios, x.id, agora), futuro, agora)) r.add(x);
        }
        return r;
    }

    /** Uma vez por dia: avisa quando aparece gente nova na lista de sumidos. */
    public static void conferirSumidos(Context c) {
        long agora = System.currentTimeMillis();
        List<Horario> horarios = horarios(c);
        List<Cliente> lista = sumidos(c, agora);
        java.util.Set<String> avisados = prefs(c).getStringSet("avisados", new java.util.HashSet<String>());
        java.util.Set<String> agoraSumidos = new java.util.HashSet<String>();
        boolean novidade = false;
        for (Cliente x : lista) {
            String chave = x.id + ":" + ultimaVisita(horarios, x.id, agora);
            agoraSumidos.add(chave);
            if (!avisados.contains(chave)) novidade = true;
        }
        prefs(c).edit().putStringSet("avisados", agoraSumidos).commit();
        if (novidade) Avisos.sumidos(c, lista.size());
    }

    public static class Resumo {
        public long recebido;   // atendidos e renovações
        public long renovado;   // só as renovações
        public int renovacoes;
        public int semValor;    // renovações anotadas sem valor
        public long previsto;   // marcados e confirmados
        public int atendidos;
        public int faltas;
        public int aMarcar;     // já passaram e ninguém disse se foi atendido
    }

    public static Resumo resumoDoMes(Context c, int ano, int mes, long agora) {
        Resumo r = new Resumo();
        Calendar d = Calendar.getInstance();
        for (Horario h : horarios(c)) {
            d.setTimeInMillis(h.inicio);
            if (d.get(Calendar.YEAR) != ano || d.get(Calendar.MONTH) != mes) continue;
            if (h.situacao == Horario.ATENDIDO) {
                r.recebido += h.valor;
                r.atendidos++;
            } else if (h.situacao == Horario.FALTOU) {
                r.faltas++;
            } else if (h.situacao != Horario.CANCELADO) {
                if (h.inicio <= agora) r.aMarcar++;
                else r.previsto += h.valor;
            }
        }
        JSONArray pagos = pagamentos(c);
        for (int i = 0; i < pagos.length(); i++) {
            org.json.JSONObject o = pagos.optJSONObject(i);
            if (o == null) continue;
            d.setTimeInMillis(o.optLong("quando"));
            if (d.get(Calendar.YEAR) != ano || d.get(Calendar.MONTH) != mes) continue;
            long v = o.optLong("centavos");
            r.renovacoes++;
            r.renovado += v;
            r.recebido += v;
            if (v == 0) r.semValor++;
        }
        return r;
    }

    // ---------------- preferência de app ----------------

    public static String pacotePadrao(Context c) {
        String salvo = prefs(c).getString("pacote", null);
        if (salvo != null) return salvo;
        if (!WhatsApp.instalado(c, WhatsApp.BUSINESS) && WhatsApp.instalado(c, WhatsApp.NORMAL)) {
            return WhatsApp.NORMAL;
        }
        return WhatsApp.BUSINESS;
    }

    public static void lembrarPacote(Context c, String pacote) {
        prefs(c).edit().putString("pacote", pacote).commit();
    }
}
