import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.jadilson.jaagenda.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.List;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = "../ja-agenda/app/src/main/AndroidManifest.xml", sdk = 26, shadows = {AlarmeShadow.class})
public class SmokeTest {
    @Before public void limpar() { AlarmeShadow.marcados.clear(); }

    static <T extends View> T v(Activity a, int id) { return (T) a.findViewById(id); }

    Context c() { return RuntimeEnvironment.application; }

    Agendamento novo(String pacote, long quando, int repetir, boolean auto) {
        Agendamento a = new Agendamento();
        a.nome = "Maria"; a.telefone = "5547999998888"; a.mensagem = "Feliz aniversário!";
        a.pacote = pacote; a.base = quando; a.quando = quando; a.repetir = repetir; a.automatico = auto;
        Banco.salvar(c(), a);
        return a;
    }

    void instalar(String pkg) {
        PackageInfo p = new PackageInfo(); p.packageName = pkg;
        shadowOf(c().getPackageManager()).addPackage(p);
    }

    @Test
    public void criarPelaTelaNosDoisWhatsApps() {
        for (int radio : new int[]{R.id.appNormal, R.id.appBusiness}) {
            EditarActivity e = Robolectric.buildActivity(EditarActivity.class).setup().get();
            v(e, R.id.salvar).performClick();           // vazio: não salva
            assertFalse(e.isFinishing());
            ((EditText) v(e, R.id.nome)).setText("Cliente");
            ((EditText) v(e, R.id.telefone)).setText("(47) 99999-8888");
            ((EditText) v(e, R.id.mensagem)).setText("Parabéns");
            ((RadioGroup) v(e, R.id.app)).check(radio);
            ((Spinner) v(e, R.id.repetir)).setSelection(3);
            v(e, R.id.salvar).performClick();
            assertTrue(e.isFinishing());
        }
        List<Agendamento> l = Banco.todos(c());
        assertEquals(2, l.size());
        assertEquals(WhatsApp.NORMAL, l.get(0).pacote);
        assertEquals(WhatsApp.BUSINESS, l.get(1).pacote);
        assertEquals("5547999998888", l.get(0).telefone);
        assertEquals(Regras.TODO_ANO, l.get(0).repetir);
        assertFalse(AlarmeShadow.marcados.isEmpty());
    }

    @Test
    public void telaInicialEAbas() {
        novo(WhatsApp.NORMAL, System.currentTimeMillis() + 3600000, 0, true);
        Agendamento f = novo(WhatsApp.BUSINESS, System.currentTimeMillis() - 1000, 0, true);
        Banco.situacao(c(), f.id, Agendamento.FALHOU, "Não achei o botão");
        MainActivity m = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        v(m, R.id.navMensagens).performClick();
        LinearLayout lista = v(m, R.id.lista);
        assertEquals(1, lista.getChildCount());
        v(m, R.id.abaFeitas).performClick();
        lista = v(m, R.id.lista);
        assertEquals(1, lista.getChildCount());
        assertEquals("Abrir conversa", ((Button) lista.getChildAt(0).findViewById(R.id.acao)).getText().toString());
        assertTrue(((ViewGroup) v(m, R.id.avisos)).getChildCount() >= 1);
        // aviso de acessibilidade abre o texto de consentimento
        View aviso = ((ViewGroup) v(m, R.id.avisos)).getChildAt(0);
        aviso.findViewById(R.id.avisoBotao).performClick();
    }

    @Test
    public void horaChegouSemEnvioAutomaticoViraAviso() {
        Agendamento a = novo(WhatsApp.NORMAL, System.currentTimeMillis(), Regras.TODO_ANO, true);
        new AlarmeReceiver().onReceive(c(), new Intent().putExtra(Agendador.EXTRA_ID, a.id));
        List<Agendamento> l = Banco.todos(c());
        assertEquals(2, l.size());                      // a próxima + a vez de agora
        assertEquals(Agendamento.PENDENTE, l.get(0).situacao);
        assertTrue(l.get(0).quando > System.currentTimeMillis() + 300L * 86400000);
        assertEquals(Agendamento.AGUARDANDO, l.get(1).situacao);
        assertEquals(1, shadowOf((NotificationManager) c().getSystemService(Context.NOTIFICATION_SERVICE)).size());
        new AlarmeReceiver().onReceive(c(), new Intent().putExtra(Agendador.EXTRA_ID, a.id));  // repetido: nada
        assertEquals(2, Banco.todos(c()).size());
    }

    @Test
    public void tocarNoAvisoAbreOWhatsAppCerto() {
        for (String pkg : new String[]{WhatsApp.NORMAL, WhatsApp.BUSINESS}) {
            instalar(pkg);
            Agendamento a = novo(pkg, System.currentTimeMillis(), 0, false);
            Banco.situacao(c(), a.id, Agendamento.AGUARDANDO, "");
            Robolectric.buildActivity(DisparoActivity.class,
                    new Intent().putExtra(Agendador.EXTRA_ID, a.id)).create();
            Robolectric.flushForegroundThreadScheduler();
            Intent i = shadowOf(RuntimeEnvironment.application).getNextStartedActivity();
            assertEquals(pkg, i.getPackage());
            assertEquals("https://api.whatsapp.com/send?phone=5547999998888&text=Feliz%20anivers%C3%A1rio!",
                    i.getDataString());
            assertEquals(Agendamento.ABERTA, Banco.buscar(c(), a.id).situacao);
        }
    }

    @Test
    public void bootRemarcaEAvisaAtrasada() {
        novo(WhatsApp.NORMAL, System.currentTimeMillis() + 3600000, 0, true);
        Agendamento velha = novo(WhatsApp.NORMAL, System.currentTimeMillis() - 3600000, 0, true);
        new BootReceiver().onReceive(c(), new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertEquals(Agendamento.AGUARDANDO, Banco.buscar(c(), velha.id).situacao);
        assertFalse(AlarmeShadow.marcados.isEmpty());
    }

    @Test
    public void servicoEnvioSobe() {
        ServicoEnvio s = Robolectric.buildService(ServicoEnvio.class).create().get();
        assertNotNull(s);
        assertFalse(ServicoEnvio.enviar("x"));
    }

    Cliente cliente(String nome, int dia, int mes, boolean parabens) {
        Cliente x = new Cliente();
        x.nome = nome; x.telefone = "5547999998888"; x.dia = dia; x.mes = mes; x.parabens = parabens;
        Negocio.salvarCliente(c(), x);
        return x;
    }

    Horario horario(Cliente x, long inicio, int lembrete) {
        Horario h = new Horario();
        h.clienteId = x.id; h.nome = x.nome; h.telefone = x.telefone;
        h.inicio = inicio; h.minutos = 60; h.valor = 5000; h.lembreteMin = lembrete;
        return h;
    }

    int pendentes(String origem) {
        int n = 0;
        for (Agendamento a : Banco.todos(c())) if (a.origem.equals(origem) && a.situacao == Agendamento.PENDENTE) n++;
        return n;
    }

    @Test
    public void naoMarcaDoisNoMesmoHorarioECuidaDoLembrete() {
        Cliente a = cliente("Ana", 0, 0, false), b = cliente("Bia", 0, 0, false);
        long t = System.currentTimeMillis() + 3 * 86400000L;
        Horario h = horario(a, t, 1440);
        assertNull(Negocio.salvarHorario(c(), h));
        assertEquals(1, pendentes("lembrete:" + h.id));
        assertNotNull(Negocio.salvarHorario(c(), horario(b, t + 30 * 60000L, 0)));
        assertNull(Negocio.salvarHorario(c(), horario(b, t + 60 * 60000L, 0)));
        assertEquals(2, Negocio.horarios(c()).size());
        // remarcar leva o lembrete junto, sem duplicar
        h.inicio = t + 86400000L;
        assertNull(Negocio.salvarHorario(c(), h));
        assertEquals(1, pendentes("lembrete:" + h.id));
        h.situacao = Horario.CONFIRMADO;
        Negocio.salvarHorario(c(), h);
        assertEquals(1, pendentes("lembrete:" + h.id));
        h.situacao = Horario.CANCELADO;
        Negocio.salvarHorario(c(), h);
        assertEquals(0, pendentes("lembrete:" + h.id));
        // cancelado libera o horário
        assertNull(Negocio.salvarHorario(c(), horario(b, h.inicio, 0)));
    }

    @Test
    public void parabensSumidosEResumo() {
        Cliente a = cliente("Ana", 25, 3, true);
        assertEquals(1, pendentes("niver:" + a.id));
        Negocio.salvarCliente(c(), a);
        assertEquals(1, pendentes("niver:" + a.id));
        long agora = System.currentTimeMillis();
        Horario velho = horario(a, agora - 40L * 86400000, 1440);
        velho.situacao = Horario.ATENDIDO;
        Negocio.salvarHorario(c(), velho);
        assertEquals(1, Negocio.sumidos(c(), agora).size());
        Negocio.conferirSumidos(c());
        assertEquals(1, shadowOf((NotificationManager) c().getSystemService(Context.NOTIFICATION_SERVICE)).size());
        java.util.Calendar d = java.util.Calendar.getInstance();
        d.setTimeInMillis(velho.inicio);
        Negocio.Resumo r = Negocio.resumoDoMes(c(), d.get(java.util.Calendar.YEAR), d.get(java.util.Calendar.MONTH), agora);
        assertEquals(5000, r.recebido);
        Negocio.salvarHorario(c(), horario(a, agora + 86400000L, 0));
        assertEquals(0, Negocio.sumidos(c(), agora).size());
        Negocio.excluirCliente(c(), a.id);
        assertEquals(0, pendentes("niver:" + a.id));
        assertEquals(1, Negocio.horarios(c()).size());   // o passado fica no resumo
    }

    @Test
    public void telasNovasEFormularios() {
        MainActivity m = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        for (int nav : new int[]{R.id.navClientes, R.id.navMensagens, R.id.navResumo, R.id.navAgenda}) v(m, nav).performClick();
        ClienteActivity tc = Robolectric.buildActivity(ClienteActivity.class).setup().get();
        ((EditText) v(tc, R.id.nome)).setText("Carla");
        ((EditText) v(tc, R.id.telefone)).setText("47 99999-8888");
        android.widget.Spinner dia = (android.widget.Spinner) v(tc, R.id.aniversarioDia);
        android.widget.Spinner mes = (android.widget.Spinner) v(tc, R.id.aniversarioMes);
        assertEquals(32, dia.getCount());
        assertEquals(13, mes.getCount());
        dia.setSelection(31);                 // só o dia
        v(tc, R.id.salvar).performClick();
        assertFalse(tc.isFinishing());
        mes.setSelection(4);                  // 31 de abril não existe
        v(tc, R.id.salvar).performClick();
        assertFalse(tc.isFinishing());
        dia.setSelection(10);
        mes.setSelection(5);
        ((android.widget.Switch) v(tc, R.id.parabens)).setChecked(true);
        assertEquals("Horário do parabéns: 09:00", ((android.widget.Button) v(tc, R.id.horaParabens)).getText().toString());
        v(tc, R.id.horaParabens).performClick();
        android.app.TimePickerDialog relogio =
                (android.app.TimePickerDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        relogio.updateTime(14, 30);
        relogio.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        assertEquals("Horário do parabéns: 14:30", ((android.widget.Button) v(tc, R.id.horaParabens)).getText().toString());
        v(tc, R.id.salvar).performClick();
        java.util.Calendar marcado = null;
        for (Agendamento a : Banco.todos(c())) {
            if (!a.origem.startsWith("niver:")) continue;
            marcado = java.util.Calendar.getInstance();
            marcado.setTimeInMillis(a.quando);
        }
        assertEquals(14, marcado.get(java.util.Calendar.HOUR_OF_DAY));
        assertEquals(30, marcado.get(java.util.Calendar.MINUTE));
        assertTrue(tc.isFinishing());
        assertEquals(10, Negocio.clientes(c()).get(0).dia);
        assertEquals(5, Negocio.clientes(c()).get(0).mes);
        String id = Negocio.clientes(c()).get(0).id;
        HorarioActivity th = Robolectric.buildActivity(HorarioActivity.class,
                new Intent().putExtra(HorarioActivity.EXTRA_CLIENTE, id)).setup().get();
        ((EditText) v(th, R.id.valor)).setText("80,00");
        v(th, R.id.salvar).performClick();
        assertTrue(th.isFinishing());
        assertEquals(8000, Negocio.horarios(c()).get(0).valor);
        assertEquals(0, Negocio.horarios(c()).get(0).lembreteMin);   // sem lembrete se ninguém pediu
        // telas com dados: agenda, clientes e edição
        for (int nav : new int[]{R.id.navAgenda, R.id.navClientes, R.id.navResumo}) v(m, nav).performClick();
        v(m, R.id.navClientes).performClick();
        assertEquals(1, ((LinearLayout) v(m, R.id.listaClientes)).getChildCount());
        Robolectric.buildActivity(HorarioActivity.class,
                new Intent().putExtra(Agendador.EXTRA_ID, Negocio.horarios(c()).get(0).id)).setup();
        ClienteActivity salvo = Robolectric.buildActivity(ClienteActivity.class,
                new Intent().putExtra(Agendador.EXTRA_ID, id)).setup().get();
        assertEquals(10, ((android.widget.Spinner) v(salvo, R.id.aniversarioDia)).getSelectedItemPosition());
        assertEquals(5, ((android.widget.Spinner) v(salvo, R.id.aniversarioMes)).getSelectedItemPosition());
    }

    private String ddmmaaaa(int daqui) {
        java.util.Calendar d = java.util.Calendar.getInstance();
        d.add(java.util.Calendar.DAY_OF_MONTH, daqui);
        return new java.text.SimpleDateFormat("dd/MM/yyyy").format(d.getTime());
    }

    private String pix = "CHAVE-TESTE";

    private Negocio.Plano importar(String csv) {
        Negocio.Plano p = Negocio.planejar(c(), Lista.ler(csv), Lista.TEXTO_PADRAO, pix, WhatsApp.BUSINESS, true,
                System.currentTimeMillis());
        Negocio.importar(c(), p);
        return p;
    }

    @Test
    public void importarListaDeVencimentos() {
        String topo = "nome;telefone;vencimento\n";
        String csv = topo + "Ana;47999990001;" + ddmmaaaa(10) + "\nBia;47999990002;" + ddmmaaaa(10)
                + "\nCaio;;" + ddmmaaaa(10) + "\nDuda;47999990004;\nEli;47999990005;" + ddmmaaaa(-1)
                + "\nFabi;47999990006;" + ddmmaaaa(200);
        Negocio.Plano p = importar(csv);
        assertEquals(6, p.linhas);
        assertEquals(3, p.novos.size());
        assertEquals(1, p.semTelefone);
        assertEquals(1, p.semVencimento);
        assertEquals(1, p.vencidos);
        assertEquals(3, Banco.todos(c()).size());
        assertEquals(4, Negocio.clientes(c()).size());
        assertEquals(2, AlarmeShadow.marcados.size());      // o de 200 dias espera chegar perto
        assertEquals(2 * 60000L, p.novos.get(1).quando - p.novos.get(0).quando);
        // de novo: nada duplica
        p = importar(csv);
        assertEquals(0, p.novos.size());
        assertEquals(3, p.repetidos);
        assertEquals(0, p.clientesNovos);
        assertEquals(3, Banco.todos(c()).size());
        // Ana renovou: sai o aviso antigo e entra o novo
        p = importar(topo + "Ana;47999990001;" + ddmmaaaa(40));
        assertEquals(1, p.removidos);
        assertEquals(1, p.novos.size());
        assertEquals(3, Banco.todos(c()).size());
        // aviso já enviado não volta
        Agendamento bia = null;
        for (Agendamento a : Banco.todos(c())) if (a.nome.equals("Bia")) bia = a;
        Banco.situacao(c(), bia.id, Agendamento.ENVIADA, "");
        assertEquals(0, importar(csv.replace("Ana;47999990001;" + ddmmaaaa(10), "Ana;47999990001;" + ddmmaaaa(40))).novos.size());
        // excluir o cliente leva os avisos dele
        for (Cliente x : Negocio.clientes(c())) if (x.nome.equals("Ana")) Negocio.excluirCliente(c(), x.id);
        assertEquals(2, Banco.todos(c()).size());
    }

    @Test
    public void doisClientesNoMesmoNumeroEMesmoDia() {
        String csv = "nome;telefone;vencimento;valor\nRosa;47999990009;" + ddmmaaaa(10) + ";20\nRui;47999990009;"
                + ddmmaaaa(10) + ";20";
        Negocio.Plano p = importar(csv);
        assertEquals(2, p.novos.size());
        assertEquals(2, Negocio.clientes(c()).size());
        assertEquals("R$ 20,00", Negocio.clientes(c()).get(0).valorPlano);
        assertTrue(p.novos.get(0).mensagem.contains("R$ 20,00"));
        p = importar(csv);
        assertEquals(0, p.novos.size());
        assertEquals(0, p.removidos);
        assertEquals(0, p.clientesNovos);
        pix = "OUTRA-CHAVE";
        p = importar(csv);
        assertEquals(2, p.atualizados);
        assertEquals(2, Banco.todos(c()).size());
        assertTrue(Banco.todos(c()).get(0).mensagem.contains("OUTRA-CHAVE"));
    }

    private Agendamento pendenteDe(String nome) {
        Agendamento r = null;
        for (Agendamento a : Banco.todos(c())) {
            if (a.nome.equals(nome) && a.situacao == Agendamento.PENDENTE) {
                assertNull(r);
                r = a;
            }
        }
        return r;
    }

    private static String br(int[] d) {
        return Lista.dataBr(d);
    }

    @Test
    public void vencimentoRepeteTodoMes() {
        String csv = "nome;telefone;vencimento\nAna;47999990001;" + ddmmaaaa(10);
        importar(csv);
        Agendamento a = pendenteDe("Ana");
        assertEquals(Regras.TODO_MES, a.repetir);
        int[] primeira = Lista.lerData(ddmmaaaa(10));
        int[] segunda = Lista.somarMeses(primeira, 1);
        // chega a hora do primeiro
        a.base = a.quando = System.currentTimeMillis() - 1000;
        Banco.salvar(c(), a);
        Agendador.chegouHora(c(), a.id);
        assertEquals(2, Banco.todos(c()).size());
        Agendamento p = pendenteDe("Ana");
        assertEquals(Lista.chaveData(segunda), p.vence);
        assertTrue(p.mensagem.contains(br(segunda)));
        assertFalse(p.mensagem.contains(br(primeira)));
        assertEquals(Lista.avisoNaHora(segunda, a.quando), p.quando);
        // importar a mesma lista, ou a já renovada no painel, não duplica
        assertEquals(0, importar(csv).novos.size());
        assertEquals(0, importar("nome;telefone;vencimento\nAna;47999990001;" + br(segunda)).novos.size());
        assertEquals(1, Banco.todos(c()).size());    // renovou: o aviso antigo que esperava o toque sai
        assertEquals(p.id, pendenteDe("Ana").id);
        // excluir o cliente para a repetição
        Negocio.excluirCliente(c(), Negocio.clientes(c()).get(0).id);
        assertNull(pendenteDe("Ana"));
    }

    @Test
    public void avisosDaVersaoAnteriorViramMensais() {
        importar("nome;telefone;vencimento\nAna;47999990001;" + ddmmaaaa(10) + "\nBia;47999990002;" + ddmmaaaa(10));
        for (Agendamento a : Banco.todos(c())) {     // como a 0.5 gravava
            a.repetir = Regras.UMA_VEZ;
            a.vence = "";
            if (a.nome.equals("Bia")) a.situacao = Agendamento.ENVIADA;
            Banco.salvar(c(), a);
        }
        c().getSharedPreferences("negocio", 0).edit().remove("mensal").commit();
        Agendador.reconciliar(c());
        Agendador.reconciliar(c());
        assertEquals(3, Banco.todos(c()).size());
        assertEquals(Regras.TODO_MES, pendenteDe("Ana").repetir);
        assertEquals(Lista.chaveData(Lista.somarMeses(Lista.lerData(ddmmaaaa(10)), 1)), pendenteDe("Bia").vence);
    }

    @Test
    public void excluirUmNaoApagaOOutroDoMesmoNumero() {
        importar("nome;telefone;vencimento\nRosa;47999990009;" + ddmmaaaa(10) + "\nRui;47999990009;" + ddmmaaaa(10));
        for (Cliente x : Negocio.clientes(c())) if (x.nome.equals("Rosa")) Negocio.excluirCliente(c(), x.id);
        assertNull(pendenteDe("Rosa"));
        assertNotNull(pendenteDe("Rui"));
    }

    @Test
    public void telaDeImportar() throws Exception {
        java.io.File f = java.io.File.createTempFile("lista", ".csv");
        java.io.FileOutputStream o = new java.io.FileOutputStream(f);
        o.write(("nome;telefone;vencimento\nAna;47999990001;" + ddmmaaaa(10)).getBytes("UTF-8"));
        o.close();
        MainActivity m = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        v(m, R.id.navClientes).performClick();
        v(m, R.id.importar).performClick();
        ImportarActivity t = Robolectric.buildActivity(ImportarActivity.class).setup().get();
        assertEquals(View.GONE, v(t, R.id.agendar).getVisibility());
        shadowOf(c().getContentResolver()).registerInputStream(android.net.Uri.parse("content://lista"),
                new java.io.FileInputStream(f));
        java.lang.reflect.Method abrir = ImportarActivity.class.getDeclaredMethod("onActivityResult",
                int.class, int.class, Intent.class);
        abrir.setAccessible(true);
        abrir.invoke(t, 20, Activity.RESULT_OK, new Intent().setData(android.net.Uri.parse("content://lista")));
        assertEquals(View.GONE, v(t, R.id.agendar).getVisibility());   // falta a chave Pix
        ((EditText) v(t, R.id.pix)).setText("CHAVE-TESTE");
        assertEquals("Agendar 1 aviso", ((Button) v(t, R.id.agendar)).getText().toString());
        assertEquals(0, Banco.todos(c()).size());           // a prévia não grava
        v(t, R.id.agendar).performClick();
        assertTrue(t.isFinishing());
        assertEquals(1, Banco.todos(c()).size());
    }

    private String completo() {
        return "nome;telefone;vencimento;valor;usuario\nAna;47999990001;" + ddmmaaaa(10) + ";25;111\nBia;47999990002;"
                + ddmmaaaa(10) + ";30;222\nCaio;47999990003;" + ddmmaaaa(12) + ";25;333";
    }

    private Cliente chamado(String nome) {
        for (Cliente x : Negocio.clientes(c())) if (x.nome.equals(nome)) return x;
        return null;
    }

    private static int minutos(long quando) {
        java.util.Calendar d = java.util.Calendar.getInstance();
        d.setTimeInMillis(quando);
        return d.get(java.util.Calendar.HOUR_OF_DAY) * 60 + d.get(java.util.Calendar.MINUTE);
    }

    @Test
    public void renovouTrocaOVencimentoERepetePeloPlano() {
        importar(completo());
        Agendamento antes = pendenteDe("Ana");
        int[] venc = Lista.lerData(ddmmaaaa(10));
        int[] novo = Negocio.novoVencimento(chamado("Ana"), 3, System.currentTimeMillis());
        assertEquals(Lista.chaveData(Lista.somarMeses(venc, 3)), Lista.chaveData(novo));
        assertNull(Negocio.renovar(c(), chamado("Ana").id, 3, novo, "70", System.currentTimeMillis()));
        assertEquals(3, Banco.todos(c()).size());
        Agendamento a = pendenteDe("Ana");
        assertNotEquals(antes.id, a.id);
        assertEquals(3, a.meses);
        assertEquals(Lista.chaveData(novo), a.vence);
        assertTrue(a.mensagem.contains(br(novo)));
        assertFalse(a.mensagem.contains(br(venc)));
        assertTrue(a.mensagem.contains("R$ 70,00"));
        assertTrue(a.mensagem.contains("*111*"));
        assertEquals(Lista.avisoNaHora(novo, antes.quando), a.quando);
        assertEquals(Lista.chaveData(novo), chamado("Ana").vencimento);
        assertEquals(3, chamado("Ana").plano);
        assertEquals("R$ 70,00", chamado("Ana").valorPlano);
        // a lista antiga, ainda com a data de antes, não desfaz a renovação
        Negocio.Plano p = importar(completo());
        assertEquals(0, p.novos.size());
        assertEquals(0, p.removidos);
        assertEquals(Lista.chaveData(novo), chamado("Ana").vencimento);
        assertEquals(a.id, pendenteDe("Ana").id);
        // o painel já com a data nova também não duplica
        p = importar("nome;telefone;vencimento;valor;usuario\nAna;47999990001;" + br(novo) + ";70;111");
        assertEquals(0, p.novos.size());
        assertEquals(0, p.removidos);
        assertEquals(3, Banco.todos(c()).size());
        // depois de sair, o próximo é daqui a 3 meses
        a = pendenteDe("Ana");
        a.base = a.quando = System.currentTimeMillis() - 1000;
        Banco.salvar(c(), a);
        Agendador.chegouHora(c(), a.id);
        assertEquals(Lista.chaveData(Lista.somarMeses(novo, 3)), pendenteDe("Ana").vence);
    }

    @Test
    public void renovouSemAvisoPendenteCriaUm() {
        importar(completo());
        Banco.excluir(c(), pendenteDe("Ana").id);
        Negocio.lembrarChavePix(c(), "CHAVE-TESTE");
        int[] novo = Negocio.novoVencimento(chamado("Ana"), 1, System.currentTimeMillis());
        assertNull(Negocio.renovar(c(), chamado("Ana").id, 1, novo, "", System.currentTimeMillis()));
        assertTrue(pendenteDe("Ana").mensagem.contains(br(novo)));
        assertTrue(pendenteDe("Ana").mensagem.contains("R$ 25,00"));
        assertNotNull(Negocio.renovar(c(), chamado("Ana").id, 1, novo, "abc", System.currentTimeMillis()));
    }

    @Test
    public void mudarTextoEHorarioDeTodos() {
        importar(completo());
        Negocio.lembrarModeloVencimento(c(), Lista.TEXTO_PADRAO);
        Agendamento c = pendenteDe("Caio");
        c.mensagem = "Caio, me chama.";
        Banco.salvar(c(), c);
        String modelo = "Oi {nome}, teu plano de R$ {valor} vence {data}. Usuário {usuario}. Pix {pix}";
        Negocio.Mudanca previa = Negocio.planejarMudanca(c(), modelo, "CHAVE-NOVA", 14, 30, System.currentTimeMillis());
        assertEquals(3, previa.avisos.size());
        assertEquals(1, previa.textoProprio);
        assertEquals(9 * 60, minutos(pendenteDe("Ana").quando));          // a prévia não grava
        Negocio.mudarAvisos(c(), modelo, "CHAVE-NOVA", 14, 30, System.currentTimeMillis());
        assertEquals(3, Banco.todos(c()).size());
        assertEquals("Oi Ana, teu plano de R$ 25,00 vence " + ddmmaaaa(10) + ". Usuário 111. Pix CHAVE-NOVA",
                pendenteDe("Ana").mensagem);
        assertEquals("Oi Bia, teu plano de R$ 30,00 vence " + ddmmaaaa(10) + ". Usuário 222. Pix CHAVE-NOVA",
                pendenteDe("Bia").mensagem);
        assertEquals("Caio, me chama.", pendenteDe("Caio").mensagem);
        assertEquals(14 * 60 + 30, minutos(pendenteDe("Ana").quando));
        assertEquals(14 * 60 + 32, minutos(pendenteDe("Bia").quando));
        assertEquals(14 * 60 + 30, minutos(pendenteDe("Caio").quando));
        // mudar de novo, a partir do modelo novo
        Negocio.mudarAvisos(c(), "{usuario}: {data} ({valor}) {pix}", "CHAVE-NOVA", 8, 0, System.currentTimeMillis());
        assertEquals("111: " + ddmmaaaa(10) + " (25,00) CHAVE-NOVA", pendenteDe("Ana").mensagem);
        // quem entra depois sai no mesmo horário
        Negocio.Plano p = Negocio.planejar(c(), Lista.ler("nome;telefone;vencimento\nDu;47999990004;" + ddmmaaaa(20)),
                Negocio.modeloVencimento(c()), "CHAVE-NOVA", WhatsApp.BUSINESS, true, System.currentTimeMillis());
        assertEquals(8 * 60, minutos(p.novos.get(0).quando));
    }

    @Test
    public void backupIdaEVolta() throws Exception {
        importar(completo());
        Negocio.lembrarChavePix(c(), "CHAVE-TESTE");
        novo(WhatsApp.NORMAL, System.currentTimeMillis() + 3600000, Regras.UMA_VEZ, true);
        String arquivo = Backup.exportar(c());
        assertTrue(arquivo.contains("CHAVE-TESTE"));
        for (Cliente x : Negocio.clientes(c())) Negocio.excluirCliente(c(), x.id);
        Negocio.lembrarChavePix(c(), "OUTRA");
        novo(WhatsApp.NORMAL, System.currentTimeMillis() + 3600000, Regras.UMA_VEZ, true);
        AlarmeShadow.marcados.clear();
        Backup.Conteudo k = Backup.ler(arquivo);
        assertEquals(3, k.clientes);
        assertEquals(4, k.pendentes);
        Backup.restaurar(c(), k, System.currentTimeMillis());
        assertEquals(3, Negocio.clientes(c()).size());
        assertEquals(4, Banco.todos(c()).size());
        assertEquals("CHAVE-TESTE", Negocio.chavePix(c()));
        assertTrue(AlarmeShadow.marcados.size() >= 4);
        assertEquals(0, importar(completo()).novos.size());
        for (String ruim : new String[]{"", "oi", "{\"app\":\"outro\"}", "{\"app\":\"ja-agenda\",\"formato\":1}"}) {
            try {
                Backup.ler(ruim);
                fail(ruim);
            } catch (IllegalArgumentException esperado) {
                // arquivo recusado antes de mexer em qualquer coisa
            }
        }
    }

    @Test
    public void restaurarNaoEnviaOQueJaPassou() throws Exception {
        long agora = System.currentTimeMillis();
        novo(WhatsApp.NORMAL, agora - 3600000, Regras.UMA_VEZ, true);
        novo(WhatsApp.NORMAL, agora - 3600000, Regras.TODO_MES, true);
        Agendamento e = novo(WhatsApp.NORMAL, agora - 3600000, Regras.UMA_VEZ, true);
        Banco.situacao(c(), e.id, Agendamento.AGUARDANDO, "");
        novo(WhatsApp.NORMAL, agora - 40L * 86400000, Regras.TODO_ANO, true);
        Backup.Conteudo k = Backup.ler(Backup.exportar(c()));
        AlarmeShadow.marcados.clear();
        Backup.restaurar(c(), k, agora);
        int pendentes = 0, falhas = 0;
        for (Agendamento a : Banco.todos(c())) {
            if (a.situacao == Agendamento.PENDENTE) {
                pendentes++;
                assertTrue(a.quando > agora);
            } else {
                assertEquals(Agendamento.FALHOU, a.situacao);
                falhas++;
            }
        }
        assertEquals(2, pendentes);
        assertEquals(3, falhas);
    }

    @Test
    public void atualizarDaVersao07NaoPerdeNemDuplica() throws Exception {
        StringBuilder csv = new StringBuilder("nome;telefone;vencimento\n");
        for (int i = 0; i < 36; i++) {
            csv.append("Cli").append(i).append(";479999").append(String.format("%05d", i)).append(';')
                    .append(ddmmaaaa(3 + i)).append('\n');
        }
        importar(csv.toString());
        org.json.JSONArray j = new org.json.JSONArray();
        for (Agendamento a : Banco.todos(c())) {     // como a 0.7 gravava
            org.json.JSONObject o = a.paraJson();
            o.remove("meses");
            o.remove("anterior");
            o.remove("usuario");
            o.remove("horaVence");
            j.put(o);
        }
        c().getSharedPreferences("agenda", 0).edit().putString("itens", j.toString()).commit();
        List<Agendamento> antes = Banco.todos(c());
        Agendador.reconciliar(c());
        List<Agendamento> depois = Banco.todos(c());
        assertEquals(36, depois.size());
        for (int i = 0; i < 36; i++) {
            assertEquals(antes.get(i).quando, depois.get(i).quando);
            assertEquals(antes.get(i).mensagem, depois.get(i).mensagem);
            assertEquals(1, depois.get(i).meses);
        }
        assertEquals(0, importar(csv.toString()).novos.size());
    }

    @Test
    public void telasDaVersao08() throws Exception {
        importar(completo());
        Negocio.lembrarChavePix(c(), "CHAVE-TESTE");
        MainActivity m = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        v(m, R.id.navMensagens).performClick();
        assertEquals(View.VISIBLE, v(m, R.id.editarAvisos).getVisibility());
        v(m, R.id.editarAvisos).performClick();
        assertEquals(AvisosActivity.class.getName(),
                shadowOf(m).getNextStartedActivity().getComponent().getClassName());
        v(m, R.id.navClientes).performClick();
        v(m, R.id.backup).performClick();
        assertEquals(BackupActivity.class.getName(),
                shadowOf(m).getNextStartedActivity().getComponent().getClassName());
        LinearLayout lista = v(m, R.id.listaClientes);
        Button renovou = (Button) lista.getChildAt(0).findViewById(R.id.renovou);
        assertEquals(View.VISIBLE, renovou.getVisibility());
        renovou.performClick();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        ((RadioButton) d.findViewById(R.id.plano6)).setChecked(true);
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals(6, chamado("Ana").plano);
        assertFalse(d.isShowing());

        AvisosActivity t = Robolectric.buildActivity(AvisosActivity.class).setup().get();
        assertEquals("Mudar 3 avisos", ((Button) v(t, R.id.mudar)).getText().toString());
        v(t, R.id.mudar).performClick();
        d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue(t.isFinishing());

        BackupActivity b = Robolectric.buildActivity(BackupActivity.class).setup().get();
        java.io.File f = java.io.File.createTempFile("backup", ".json");
        java.io.FileOutputStream o = new java.io.FileOutputStream(f);
        o.write(Backup.exportar(c()).getBytes("UTF-8"));
        o.close();
        shadowOf(c().getContentResolver()).registerInputStream(android.net.Uri.parse("content://bk"),
                new java.io.FileInputStream(f));
        java.lang.reflect.Method abrir = BackupActivity.class.getDeclaredMethod("onActivityResult",
                int.class, int.class, Intent.class);
        abrir.setAccessible(true);
        abrir.invoke(b, 31, Activity.RESULT_OK, new Intent().setData(android.net.Uri.parse("content://bk")));
        d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue(b.isFinishing());
        assertEquals(3, Banco.todos(c()).size());
    }

    private Negocio.Resumo doMes() {
        java.util.Calendar h = java.util.Calendar.getInstance();
        return Negocio.resumoDoMes(c(), h.get(java.util.Calendar.YEAR), h.get(java.util.Calendar.MONTH),
                System.currentTimeMillis());
    }

    @Test
    public void renovouEntraNoResumoSemContarDuasVezes() throws Exception {
        importar(completo());
        assertEquals(0, doMes().recebido);                 // importar não é dinheiro
        long agora = System.currentTimeMillis();
        String ana = chamado("Ana").id;
        String venc = chamado("Ana").vencimento;
        assertNull(Negocio.renovar(c(), ana, 3, Negocio.novoVencimento(chamado("Ana"), 3, agora), "70", agora));
        assertNull(Negocio.renovar(c(), chamado("Bia").id, 1, Negocio.novoVencimento(chamado("Bia"), 1, agora), "", agora));
        assertEquals(10000, doMes().recebido);
        assertEquals(2, doMes().renovacoes);
        assertEquals(venc, Negocio.pagamentoDeHoje(c(), ana, agora).getString("de"));
        // corrigir o de hoje: troca o valor e conta o vencimento a partir do de antes
        int[] umMes = Lista.somarMeses(Lista.lerData(venc), 1);
        assertNull(Negocio.renovar(c(), ana, 1, umMes, "25", agora, Negocio.CORRIGIR_HOJE));
        assertEquals(2, doMes().renovacoes);
        assertEquals(5500, doMes().recebido);
        assertEquals(Lista.chaveData(umMes), chamado("Ana").vencimento);
        assertEquals(venc, pendenteDe("Ana").anterior);
        // voltar a data para trás não é pagamento
        assertNull(Negocio.renovar(c(), chamado("Caio").id, 1, Lista.lerData(chamado("Caio").vencimento), "", agora));
        assertEquals(2, doMes().renovacoes);
        // outro pagamento no mesmo dia soma
        assertNull(Negocio.renovar(c(), ana, 1, Lista.somarMeses(umMes, 1), "25", agora, Negocio.SOMAR));
        assertEquals(8000, doMes().recebido);
        // excluir o cliente não apaga o dinheiro que entrou
        Negocio.excluirCliente(c(), ana);
        assertEquals(8000, doMes().recebido);
        // vai e volta no backup; um backup antigo não apaga o que foi anotado
        String arquivo = Backup.exportar(c());
        c().getSharedPreferences("negocio", 0).edit().remove("pagamentos").commit();
        Backup.restaurar(c(), Backup.ler(arquivo), agora);
        assertEquals(8000, doMes().recebido);
        org.json.JSONObject antigo = new org.json.JSONObject(arquivo);
        antigo.remove("pagamentos");
        Backup.restaurar(c(), Backup.ler(antigo.toString()), agora);
        assertEquals(8000, doMes().recebido);
    }

    @Test
    public void segundoRenovouNoMesmoDiaPergunta() {
        importar(completo());
        Negocio.lembrarChavePix(c(), "CHAVE-TESTE");
        MainActivity m = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        v(m, R.id.navClientes).performClick();
        for (int vez = 0; vez < 2; vez++) {
            LinearLayout lista = v(m, R.id.listaClientes);
            lista.getChildAt(0).findViewById(R.id.renovou).performClick();
            android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            if (vez == 1) {
                d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();   // Corrigir
                d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            }
            d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();       // Salvar
        }
        assertEquals(1, doMes().renovacoes);
        assertEquals(2500, doMes().recebido);
        assertEquals(Lista.chaveData(Lista.somarMeses(Lista.lerData(ddmmaaaa(10)), 1)), chamado("Ana").vencimento);
        v(m, R.id.navResumo).performClick();
        assertEquals("R$ 25,00", ((TextView) v(m, R.id.recebido)).getText().toString().replace('\u00a0', ' '));
        assertTrue(((TextView) v(m, R.id.detalhes)).getText().toString().contains("Renovações de plano: 1"));
    }
}
