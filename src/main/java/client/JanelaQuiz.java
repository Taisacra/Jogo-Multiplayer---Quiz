package client;

import common.dto.PerguntaDTO;
import common.dto.PlacarDTO;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Path2D;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Janela única do jogo, com duas "cartas": a entrada (nome e servidor) e a partida.
 * Não tem lógica de jogo: só desenha o que o ControladorCliente manda (interface Tela)
 * e repassa os cliques para ele.
 *
 * Visual: fundo cinza durante a partida, faixa colorida com a categoria da pergunta,
 * alternativas brancas e, embaixo, o placar com as estrelas e o emoji de cada categoria conquistada.
 */
public class JanelaQuiz extends JFrame implements Tela {

    private static final int TOTAL_ESTRELAS = 5;

    // Cores
    static final Color FUNDO_JOGO = new Color(0xDCDCDC);
    static final Color ROXO = new Color(0x6A3DF0);
    static final Color ROXO_ESCURO = new Color(0x3B1FA8);
    static final Color DESTAQUE = ROXO;
    static final Color TEXTO = new Color(0x111111);
    static final Color TEXTO_SUAVE = new Color(0x555555);
    static final Color BRANCO = Color.WHITE;
    static final Color BORDA = new Color(0xD5DAE5);
    static final Color OK = new Color(0x3DDC84);
    static final Color OK_TEXTO = new Color(0x0B6B33);
    static final Color ERRO = new Color(0xFF5252);
    static final Color ERRO_TEXTO = new Color(0xB3261E);
    static final Color OURO = new Color(0xF2A900);

    private static final Font FONTE = new Font(Font.SANS_SERIF, Font.PLAIN, 14);

    // =====================================================================  categorias

    /** Aparência de uma categoria: emoji e cores da faixa. */
    static final class Tema {
        final String chave;   // qual desenho usar: historia, ciencia, geografia, matematica, ti
        final Color cor1, cor2, texto;

        Tema(String chave, int cor1, int cor2, int texto) {
            this.chave = chave;
            this.cor1 = new Color(cor1);
            this.cor2 = new Color(cor2);
            this.texto = new Color(texto);
        }
    }

    private static final Tema TEMA_PADRAO = new Tema("?", 0x8E6BF5, 0x3B1FA8, 0xFFFFFF);

    /** Procura o tema pelo nome da categoria, sem diferenciar acentos e maiúsculas. */
    static Tema tema(String categoria) {
        if (categoria == null) {
            return TEMA_PADRAO;
        }
        String n = Normalizer.normalize(categoria, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
        if (n.startsWith("hist")) return new Tema("historia", 0xFFD23F, 0xF0A800, 0x3A2A00);   // amarelo
        if (n.startsWith("cienc")) return new Tema("ciencia", 0x9BE564, 0x4CC16A, 0x12391C);  // verde claro
        if (n.startsWith("geo")) return new Tema("geografia", 0x6EC6FF, 0x2F8FE0, 0x08304F);    // azul claro
        if (n.startsWith("mat")) return new Tema("matematica", 0xFF6B6B, 0xD62839, 0xFFFFFF);    // vermelho
        if (n.equals("ti") || n.startsWith("tecn") || n.startsWith("info")) {
            return new Tema("ti", 0xC9A0FF, 0x8E4DDB, 0xFFFFFF);                          // lilás
        }
        return TEMA_PADRAO;
    }

    private final ControladorCliente controlador = new ControladorCliente(this);

    private final CardLayout cartas = new CardLayout();
    private final JPanel raiz = new JPanel(cartas);

    // ---- entrada ----
    private final JTextField campoNome = new JTextField();
    private final JTextField campoServidor = new JTextField("localhost");
    private final JTextField campoIpLocal = new JTextField();
    private final JTextField campoPorta = new JTextField(String.valueOf(ClienteCallbackImpl.PORTA_PADRAO));
    private final BotaoArredondado botaoEntrar = new BotaoArredondado("Entrar", ROXO, BRANCO, null);
    private final JLabel erroLogin = new JLabel(" ");

    // ---- partida ----
    private final Cabecalho cabecalho = new Cabecalho();
    private final CartaoJogador cartao1 = new CartaoJogador();
    private final CartaoJogador cartao2 = new CartaoJogador();
    private final CardLayout cartasCentro = new CardLayout();
    private final JPanel centro = new JPanel(cartasCentro);
    private final JLabel mensagemCentro = new JLabel("", SwingConstants.CENTER);
    private final CartaoPergunta cartaoPergunta = new CartaoPergunta();
    private final BotaoArredondado[] alternativas = new BotaoArredondado[4];
    private BotaoArredondado escolhida;
    private final Sobreposicao sobreposicao = new Sobreposicao();
    private final Confete confete = new Confete();
    // O aviso da resposta some sozinho: depois de alguns segundos ele já não descreve o que está na tela
    private final JLabel feedback = new JLabel(" ", SwingConstants.CENTER);
    private final Timer expirarFeedback = new Timer(4000, e -> feedback.setText(" "));
    private final Timer esconderSobreposicao = new Timer(2400, e -> sobreposicao.setVisible(false));
    private final JLabel rodape = new JLabel(" ");
    private final JLabel tituloFim = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel subtituloFim = new JLabel(" ", SwingConstants.CENTER);
    private final BotaoArredondado botaoNova = new BotaoArredondado("Jogar novamente", ROXO, BRANCO, null);

    public JanelaQuiz() {
        super("QUIZ");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { fecharJanela(); }
        });
        esconderSobreposicao.setRepeats(false);

        raiz.add(construirLogin(), "login");
        raiz.add(construirJogo(), "jogo");
        setContentPane(raiz);
        instalarAtalhos();

        setMinimumSize(new Dimension(460, 720));
        setSize(520, 860);
        setLocationRelativeTo(null);
        mostrarLogin(null);
    }

    /** Preenche os campos de entrada (usado pelos argumentos de linha de comando). */
    public void preencher(String nome, String servidor, String ipLocal, String porta) {
        if (nome != null) campoNome.setText(nome);
        if (servidor != null) campoServidor.setText(servidor);
        if (ipLocal != null) campoIpLocal.setText(ipLocal);
        if (porta != null) campoPorta.setText(porta);
    }

    // =====================================================================  construção

    private JComponent construirLogin() {
        JPanel fundo = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                // as cores das 5 categorias, em degradê na diagonal
                g2.setPaint(new LinearGradientPaint(0, 0, getWidth(), getHeight(),
                        new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
                        new Color[]{new Color(0xFF6B6B), new Color(0xFFD23F), new Color(0x9BE564),
                                new Color(0x6EC6FF), new Color(0xC9A0FF)}));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        fundo.setOpaque(true);

        JPanel cartao = new JPanel();
        cartao.setLayout(new BoxLayout(cartao, BoxLayout.Y_AXIS));
        cartao.setBackground(BRANCO);
        cartao.setBorder(new CompoundBorder(new LineBorder(BORDA, 1, true), new EmptyBorder(28, 36, 28, 36)));

        JLabel titulo = rotulo("QUIZ", 40, Font.BOLD, ROXO);
        titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = rotulo("Duelo de perguntas para dois jogadores", 14, Font.PLAIN, TEXTO_SUAVE);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        cartao.add(titulo);
        cartao.add(sub);
        cartao.add(Box.createVerticalStrut(10));
        JPanel icones = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        icones.setOpaque(false);
        icones.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (String c : new String[]{"História", "Ciência", "Geografia", "Matemática", "TI"}) {
            icones.add(new IconeCategoria(tema(c), 34));
        }
        icones.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        cartao.add(icones);
        cartao.add(Box.createVerticalStrut(14));

        adicionarCampo(cartao, "Seu nome", campoNome, null);
        adicionarCampo(cartao, "IP do servidor", campoServidor, "Use localhost se o servidor está neste computador.");
        adicionarCampo(cartao, "IP deste computador", campoIpLocal, "Só em rede: o IP desta máquina. No mesmo PC, deixe vazio.");
        adicionarCampo(cartao, "Porta do callback", campoPorta, "Mesmo PC: use uma porta diferente para cada cliente.");

        erroLogin.setForeground(ERRO_TEXTO);
        erroLogin.setFont(FONTE);
        erroLogin.setAlignmentX(Component.LEFT_ALIGNMENT);
        cartao.add(Box.createVerticalStrut(6));
        cartao.add(erroLogin);
        cartao.add(Box.createVerticalStrut(10));

        botaoEntrar.setAlignmentX(Component.LEFT_ALIGNMENT);
        botaoEntrar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        botaoEntrar.setPreferredSize(new Dimension(380, 44));
        botaoEntrar.addActionListener(e -> entrar());
        cartao.add(botaoEntrar);

        cartao.setPreferredSize(new Dimension(430, 600));
        fundo.add(cartao);

        getRootPane().setDefaultButton(botaoEntrar);
        return fundo;
    }

    private void adicionarCampo(JPanel painel, String titulo, JTextField campo, String dica) {
        JLabel r = rotulo(titulo, 13, Font.BOLD, TEXTO);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        painel.add(r);
        painel.add(Box.createVerticalStrut(4));
        campo.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        campo.setAlignmentX(Component.LEFT_ALIGNMENT);
        campo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        campo.setBorder(new CompoundBorder(new LineBorder(BORDA, 1, true), new EmptyBorder(6, 10, 6, 10)));
        painel.add(campo);
        if (dica != null) {
            JLabel d = rotulo("<html><div style='width:300px'>" + escapar(dica) + "</div></html>", 11, Font.PLAIN, TEXTO_SUAVE);
            d.setAlignmentX(Component.LEFT_ALIGNMENT);
            painel.add(Box.createVerticalStrut(3));
            painel.add(d);
        }
        painel.add(Box.createVerticalStrut(12));
    }

    private JComponent construirJogo() {
        JPanel jogo = new JPanel(new BorderLayout());
        jogo.setBackground(FUNDO_JOGO);

        jogo.add(cabecalho, BorderLayout.NORTH);

        // centro: mensagem | pergunta | fim (e, por cima de tudo, o aviso de tempo esgotado)
        centro.setOpaque(false);
        mensagemCentro.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        mensagemCentro.setForeground(TEXTO_SUAVE);
        centro.add(mensagemCentro, "msg");
        centro.add(construirPainelPergunta(), "pergunta");
        centro.add(construirPainelFim(), "fim");

        JPanel area = new JPanel();
        area.setOpaque(false);
        area.setLayout(new OverlayLayout(area));
        sobreposicao.setVisible(false);
        area.add(sobreposicao);   // o primeiro componente do OverlayLayout fica por cima
        area.add(centro);
        area.add(confete);        // o confete passa por trás do cartão, sem cobrir o texto
        jogo.add(area, BorderLayout.CENTER);

        // embaixo: aviso da resposta, placar e status
        JPanel sul = new JPanel();
        sul.setOpaque(false);
        sul.setLayout(new BoxLayout(sul, BoxLayout.Y_AXIS));
        sul.setBorder(new EmptyBorder(0, 14, 10, 14));

        feedback.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        feedback.setAlignmentX(Component.CENTER_ALIGNMENT);
        feedback.setBorder(new EmptyBorder(4, 0, 8, 0));

        JPanel placar = new JPanel(new GridLayout(1, 2, 10, 0));
        placar.setOpaque(false);
        placar.add(cartao1);
        placar.add(cartao2);
        placar.setAlignmentX(Component.CENTER_ALIGNMENT);
        placar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));

        rodape.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        rodape.setForeground(TEXTO_SUAVE);
        rodape.setAlignmentX(Component.CENTER_ALIGNMENT);
        rodape.setBorder(new EmptyBorder(6, 0, 0, 0));

        sul.add(feedback);
        sul.add(placar);
        sul.add(rodape);
        jogo.add(sul, BorderLayout.SOUTH);
        return jogo;
    }

    private JComponent construirPainelPergunta() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.add(cartaoPergunta, BorderLayout.NORTH);

        JPanel grade = new JPanel(new GridLayout(4, 1, 0, 12));
        grade.setOpaque(false);
        grade.setBorder(new EmptyBorder(24, 14, 6, 14));
        for (int i = 0; i < 4; i++) {
            final char letra = (char) ('A' + i);
            BotaoArredondado b = new BotaoArredondado(String.valueOf(letra), BRANCO, TEXTO, null);
            b.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
            b.addActionListener(e -> {
                b.destacar();
                escolhida = b;
                controlador.responder(letra);
            });
            alternativas[i] = b;
            grade.add(b);
        }
        p.add(grade, BorderLayout.CENTER);
        return p;
    }

    private JComponent construirPainelFim() {
        JPanel fora = new JPanel(new GridBagLayout());
        fora.setOpaque(false);

        PainelCartao cartao = new PainelCartao();
        cartao.setLayout(new BoxLayout(cartao, BoxLayout.Y_AXIS));
        cartao.setBorder(new EmptyBorder(34, 30, 34, 30));
        tituloFim.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 40));
        tituloFim.setAlignmentX(Component.CENTER_ALIGNMENT);
        subtituloFim.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
        subtituloFim.setForeground(TEXTO);
        subtituloFim.setAlignmentX(Component.CENTER_ALIGNMENT);
        botaoNova.setAlignmentX(Component.CENTER_ALIGNMENT);
        botaoNova.setMaximumSize(new Dimension(240, 46));
        botaoNova.setPreferredSize(new Dimension(240, 46));
        botaoNova.addActionListener(e -> controlador.novaPartida());
        cartao.add(tituloFim);
        cartao.add(Box.createVerticalStrut(10));
        cartao.add(subtituloFim);
        cartao.add(Box.createVerticalStrut(26));
        cartao.add(botaoNova);
        cartao.setPreferredSize(new Dimension(380, 260));
        fora.add(cartao);
        return fora;
    }

    /** Teclas A, B, C e D respondem, quando as alternativas estão habilitadas. */
    private void instalarAtalhos() {
        InputMap im = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = getRootPane().getActionMap();
        for (int i = 0; i < 4; i++) {
            final int k = i;
            String nome = "alternativa" + i;
            im.put(KeyStroke.getKeyStroke(KeyEvent.VK_A + i, 0), nome);
            am.put(nome, new AbstractAction() {
                @Override public boolean isEnabled() { return alternativas[k].isEnabled() && alternativas[k].isShowing(); }
                @Override public void actionPerformed(ActionEvent e) { alternativas[k].doClick(); }
            });
        }
    }

    // =====================================================================  ações da janela

    private void entrar() {
        String nome = campoNome.getText().trim();
        if (nome.isEmpty()) {
            erroLogin.setText("Digite o seu nome.");
            return;
        }
        int porta;
        try {
            porta = Integer.parseInt(campoPorta.getText().trim());
            if (porta < 1024 || porta > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            erroLogin.setText("A porta do callback deve ser um número entre 1024 e 65535.");
            return;
        }
        if (campoServidor.getText().trim().isEmpty()) {
            erroLogin.setText("Digite o IP do servidor.");
            return;
        }
        erroLogin.setText(" ");
        botaoEntrar.setEnabled(false);
        botaoEntrar.setText("Conectando...");
        controlador.conectar(nome, campoServidor.getText(), campoIpLocal.getText(), porta);
    }

    private void fecharJanela() {
        if (controlador.partidaEmAndamento()) {
            int r = JOptionPane.showConfirmDialog(this,
                    "Sair agora encerra a partida e o seu adversário vence.\nDeseja sair?",
                    "Sair da partida", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r != JOptionPane.YES_OPTION) {
                return;
            }
        }
        setEnabled(false);
        // Avisar o servidor é uma chamada de rede: fora da EDT
        new Thread(() -> {
            controlador.sairDaPartida();
            System.exit(0);
        }, "saida").start();
    }

    // =====================================================================  Tela

    @Override
    public void mostrarLogin(String mensagem) {
        botaoEntrar.setEnabled(true);
        botaoEntrar.setText("Entrar");
        erroLogin.setText(mensagem == null || mensagem.isBlank() ? " " : "<html>" + escapar(mensagem) + "</html>");
        cartas.show(raiz, "login");
        getRootPane().setDefaultButton(botaoEntrar);
        campoNome.requestFocusInWindow();
    }

    @Override
    public void mostrarEspera(String nomeJogador) {
        cartao1.atualizar(nomeJogador, List.of(), true, false);
        cartao2.atualizar("Aguardando adversário...", List.of(), false, false);
        limparPartida();
        esconderPergunta("Aguardando o adversário entrar...");
        definirStatus("Você está na fila.");
        cartas.show(raiz, "jogo");
    }

    @Override
    public void mostrarPlacar(PlacarDTO p, int meuId) {
        int vez = p.getJogadorDaVezId();
        cartao1.atualizar(p.getNomeJogador1(), p.getEstrelasJogador1(), meuId == 1, vez == 1);
        cartao2.atualizar(p.getNomeJogador2(), p.getEstrelasJogador2(), meuId == 2, vez == 2);
        cartas.show(raiz, "jogo");
    }

    @Override
    public void mostrarPergunta(PerguntaDTO p) {
        confete.parar();
        sobreposicao.setVisible(false);
        esconderSobreposicao.stop();
        escolhida = null;
        cabecalho.definir(p.getCategoria(), tema(p.getCategoria()));
        cartaoPergunta.setTexto(p.getEnunciado());
        List<String> alts = p.getAlternativas();
        for (int i = 0; i < 4; i++) {
            alternativas[i].restaurar();
            alternativas[i].setTextoQuebrado(i < alts.size() ? alts.get(i) : "");
            alternativas[i].setEnabled(true);
        }
        cartasCentro.show(centro, "pergunta");
    }

    @Override
    public void esconderPergunta(String recado) {
        confete.parar();
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
        mensagemCentro.setText("<html><div style='text-align:center'>" + escapar(recado) + "</div></html>");
        cartasCentro.show(centro, "msg");
        cabecalho.definir(null, TEMA_PADRAO);
    }

    @Override
    public void bloquearAlternativas() {
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
    }

    @Override
    public void atualizarContagem(int segundos, int total) {
        cabecalho.tempo(segundos);
    }

    @Override
    public void mostrarFeedback(String texto, boolean positivo) {
        if (texto != null && texto.toLowerCase().contains("tempo esgotado")) {
            // o tempo acabou: o aviso aparece na frente da pergunta
            feedback.setText(" ");
            sobreposicao.setVisible(true);
            esconderSobreposicao.restart();
            return;
        }
        if (escolhida != null && escolhida.estado() == BotaoArredondado.Estado.ESCOLHIDA) {
            escolhida.marcar(positivo);
        }
        feedback.setForeground(positivo ? OK_TEXTO : ERRO_TEXTO);
        feedback.setText(texto == null ? " " : "<html><div style='text-align:center'>" + escapar(texto) + "</div></html>");
        expirarFeedback.setRepeats(false);
        expirarFeedback.restart();
    }

    @Override
    public void mostrarFim(boolean venceu, String vencedor, String motivo, PlacarDTO placarFinal) {
        sobreposicao.setVisible(false);
        esconderSobreposicao.stop();
        tituloFim.setText(venceu ? "VITÓRIA!" : "DERROTA");
        tituloFim.setForeground(venceu ? OK_TEXTO : ERRO_TEXTO);
        String texto = motivo != null && !motivo.isBlank() ? motivo
                : vencedor == null ? "Partida encerrada." : (venceu ? "Você conquistou a vitória." : "Vencedor: " + vencedor + ".");
        subtituloFim.setText("<html><div style='text-align:center'>" + escapar(texto) + "</div></html>");
        // no fim ninguém está "jogando": redesenha os cartões sem o destaque de vez
        int meu = controlador.meuJogadorId();
        cartao1.atualizar(placarFinal.getNomeJogador1(), placarFinal.getEstrelasJogador1(), meu == 1, false);
        cartao2.atualizar(placarFinal.getNomeJogador2(), placarFinal.getEstrelasJogador2(), meu == 2, false);
        cabecalho.definir(null, TEMA_PADRAO);
        feedback.setText(" ");
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
        cartasCentro.show(centro, "fim");
        definirStatus("Partida encerrada.");
        confete.comemorar();
    }

    @Override
    public void definirStatus(String texto) {
        rodape.setText(texto == null || texto.isBlank() ? " " : texto);
    }

    private void limparPartida() {
        feedback.setText(" ");
        sobreposicao.setVisible(false);
        cabecalho.definir(null, TEMA_PADRAO);
    }

    // =====================================================================  apoio

    static String escapar(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static JLabel rotulo(String texto, int tamanho, int estilo, Color cor) {
        JLabel l = new JLabel(texto);
        l.setFont(new Font(Font.SANS_SERIF, estilo, tamanho));
        l.setForeground(cor);
        return l;
    }

    /** Quebra o texto em linhas que cabem na largura dada (palavras muito longas ficam sozinhas na linha). */
    static List<String> quebrar(String t, FontMetrics fm, int largura) {
        List<String> linhas = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        for (String palavra : t.split(" ")) {
            String tentativa = atual.length() == 0 ? palavra : atual + " " + palavra;
            if (fm.stringWidth(tentativa) <= largura || atual.length() == 0) {
                atual = new StringBuilder(tentativa);
            } else {
                linhas.add(atual.toString());
                atual = new StringBuilder(palavra);
            }
        }
        if (atual.length() > 0) {
            linhas.add(atual.toString());
        }
        return linhas;
    }

    // Acesso para testes (mesmo pacote)
    BotaoArredondado[] alternativas() { return alternativas; }
    String statusRodape() { return rodape.getText(); }
    ControladorCliente controlador() { return controlador; }

    // =====================================================================  componentes

    /** Faixa colorida do topo: categoria (ícone + nome) e o tempo que falta. */
    private static final class Cabecalho extends JPanel {
        private Tema tema = TEMA_PADRAO;
        private final IconeCategoria icone = new IconeCategoria(TEMA_PADRAO, 44);
        private final JLabel nome = new JLabel("QUIZ");
        private final Tempo tempo = new Tempo();

        Cabecalho() {
            setLayout(new BorderLayout(12, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(0, 20, 0, 20));
            setPreferredSize(new Dimension(100, 84));
            nome.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            JPanel esquerda = new JPanel(new GridBagLayout());
            esquerda.setOpaque(false);
            GridBagConstraints gc = new GridBagConstraints();
            gc.insets = new Insets(0, 0, 0, 12);
            esquerda.add(icone, gc);
            gc.weightx = 1;
            gc.anchor = GridBagConstraints.WEST;
            esquerda.add(nome, gc);
            add(esquerda, BorderLayout.CENTER);
            JPanel direita = new JPanel(new GridBagLayout());
            direita.setOpaque(false);
            direita.add(tempo);
            add(direita, BorderLayout.EAST);
            definir(null, TEMA_PADRAO);
        }

        void definir(String categoria, Tema t) {
            this.tema = t;
            icone.setTema(t);
            icone.setVisible(categoria != null);
            nome.setText(categoria == null ? "QUIZ" : categoria.toUpperCase());
            nome.setForeground(t.texto);
            tempo.definir(null, t.texto);
            repaint();
        }

        void tempo(int segundos) {
            tempo.definir(String.valueOf(segundos), tema.texto);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setPaint(new GradientPaint(0, 0, tema.cor1, getWidth(), 0, tema.cor2));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Relógio desenhado + número de segundos (sem fundo). */
    private static final class Tempo extends JComponent {
        private String texto = "";
        private Color cor = TEXTO;

        Tempo() {
            setPreferredSize(new Dimension(110, 44));
        }

        void definir(String t, Color c) {
            this.texto = t == null ? "" : t;
            this.cor = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (texto.isEmpty()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(cor);
            desenharRelogio(g2, 0, (getHeight() - 32) / 2, 32);
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 30));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(texto, 42, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /** Relógio de parede simples, na cor atual do Graphics2D. */
    static void desenharRelogio(Graphics2D g2, int x, int y, int d) {
        Stroke antigo = g2.getStroke();
        float e = Math.max(2f, d / 10f);
        g2.setStroke(new BasicStroke(e, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int topo = Math.round(d * 0.14f);
        g2.drawOval(x + Math.round(e), y + topo + Math.round(e), d - Math.round(2 * e), d - topo - Math.round(2 * e));
        g2.drawLine(x + d / 2 - d / 8, y + Math.round(e) / 2, x + d / 2 + d / 8, y + Math.round(e) / 2);
        int cx = x + d / 2, cy = y + topo + (d - topo) / 2;
        g2.drawLine(cx, cy, cx, cy - d / 4);
        g2.drawLine(cx, cy, cx + d / 5, cy + d / 12);
        g2.setStroke(antigo);
    }

    /** Ícone redondo da categoria, desenhado em código (fica igual em qualquer computador). */
    static final class IconeCategoria extends JComponent {
        private Tema tema;
        private final int tamanho;

        IconeCategoria(Tema tema, int tamanho) {
            this.tema = tema;
            this.tamanho = tamanho;
            setPreferredSize(new Dimension(tamanho, tamanho));
            setMinimumSize(new Dimension(tamanho, tamanho));
        }

        void setTema(Tema t) {
            this.tema = t;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int d = Math.min(getWidth(), getHeight());
            int x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
            g2.setPaint(new GradientPaint(x, y, tema.cor1, x + d, y + d, tema.cor2));
            g2.fillOval(x, y, d - 1, d - 1);
            g2.setColor(new Color(255, 255, 255, 200));
            g2.setStroke(new BasicStroke(Math.max(1.5f, d / 18f)));
            g2.drawOval(x + 1, y + 1, d - 3, d - 3);

            g2.setColor(tema.texto);
            float u = d / 100f;   // unidade: o ícone é desenhado numa grade de 100 x 100
            g2.translate(x, y);
            g2.setStroke(new BasicStroke(Math.max(1.6f, 7 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (tema.chave) {
                case "historia": {   // ampulheta
                    Path2D.Float h = new Path2D.Float();
                    h.moveTo(30 * u, 24 * u); h.lineTo(70 * u, 24 * u); h.lineTo(53 * u, 50 * u);
                    h.lineTo(70 * u, 76 * u); h.lineTo(30 * u, 76 * u); h.lineTo(47 * u, 50 * u); h.closePath();
                    g2.draw(h);
                    g2.fill(new Polygon(new int[]{Math.round(38 * u), Math.round(62 * u), Math.round(50 * u)},
                            new int[]{Math.round(74 * u), Math.round(74 * u), Math.round(60 * u)}, 3));
                    break;
                }
                case "ciencia": {    // frasco
                    Path2D.Float f = new Path2D.Float();
                    f.moveTo(42 * u, 22 * u); f.lineTo(42 * u, 46 * u); f.lineTo(24 * u, 76 * u);
                    f.lineTo(76 * u, 76 * u); f.lineTo(58 * u, 46 * u); f.lineTo(58 * u, 22 * u);
                    g2.draw(f);
                    g2.drawLine(Math.round(36 * u), Math.round(22 * u), Math.round(64 * u), Math.round(22 * u));
                    g2.fill(new Polygon(new int[]{Math.round(34 * u), Math.round(66 * u), Math.round(72 * u), Math.round(28 * u)},
                            new int[]{Math.round(60 * u), Math.round(60 * u), Math.round(74 * u), Math.round(74 * u)}, 4));
                    break;
                }
                case "geografia": {  // globo
                    g2.drawOval(Math.round(24 * u), Math.round(24 * u), Math.round(52 * u), Math.round(52 * u));
                    g2.drawOval(Math.round(39 * u), Math.round(24 * u), Math.round(22 * u), Math.round(52 * u));
                    g2.drawLine(Math.round(24 * u), Math.round(50 * u), Math.round(76 * u), Math.round(50 * u));
                    break;
                }
                case "matematica": { // sinal de dividir
                    g2.drawLine(Math.round(26 * u), Math.round(50 * u), Math.round(74 * u), Math.round(50 * u));
                    g2.fillOval(Math.round(43 * u), Math.round(23 * u), Math.round(14 * u), Math.round(14 * u));
                    g2.fillOval(Math.round(43 * u), Math.round(63 * u), Math.round(14 * u), Math.round(14 * u));
                    break;
                }
                case "ti": {         // notebook
                    g2.drawRoundRect(Math.round(27 * u), Math.round(27 * u), Math.round(46 * u), Math.round(33 * u), Math.round(5 * u), Math.round(5 * u));
                    g2.drawLine(Math.round(20 * u), Math.round(72 * u), Math.round(80 * u), Math.round(72 * u));
                    break;
                }
                default: {
                    g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.round(60 * u)));
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString("?", (d - fm.stringWidth("?")) / 2, (d - fm.getHeight()) / 2 + fm.getAscent());
                }
            }
            g2.dispose();
        }
    }

    /** Cartão branco da pergunta, com a base arredondada. O texto é centralizado e encolhe se for muito longo. */
    private static final class CartaoPergunta extends JComponent {
        private String texto = "";

        CartaoPergunta() {
            setPreferredSize(new Dimension(100, 200));
        }

        void setTexto(String t) {
            this.texto = t == null ? "" : t;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight() - 6;
            // sombra leve e o cartão (topo reto, base arredondada)
            g2.setColor(new Color(0, 0, 0, 40));
            g2.fillRoundRect(0, -40, w, h + 40 + 5, 36, 36);
            g2.setColor(BRANCO);
            g2.fillRoundRect(0, -40, w, h + 40, 36, 36);

            int largura = w - 64;
            int tam = 24;
            List<String> linhas;
            FontMetrics fm;
            do {
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, tam));
                fm = g2.getFontMetrics();
                linhas = quebrar(texto, fm, largura);
                tam -= 2;
            } while (linhas.size() * fm.getHeight() > h - 40 && tam >= 12);

            g2.setColor(TEXTO);
            int y = (h - linhas.size() * fm.getHeight()) / 2 + fm.getAscent();
            for (String linha : linhas) {
                g2.drawString(linha, (w - fm.stringWidth(linha)) / 2, y);
                y += fm.getHeight();
            }
            g2.dispose();
        }
    }

    /** Confete animado: dois jatos saindo dos cantos de baixo e caindo. Não captura cliques. */
    private static final class Confete extends JComponent {
        private static final Color[] CORES = {
                new Color(0xFF6B6B), new Color(0xFFD23F), new Color(0x4CC16A),
                new Color(0x2F8FE0), new Color(0x8E4DDB), new Color(0xFF8FB1)};

        private static final class Pedaco {
            double x, y, vx, vy, ang, vang;
            int w, h;
            Color cor;
        }

        private final List<Pedaco> pedacos = new ArrayList<>();
        private final java.util.Random sorteio = new java.util.Random();
        private final Timer relogio = new Timer(25, e -> passo());
        private int quadros;

        Confete() {
            setVisible(false);
        }

        @Override
        public boolean contains(int x, int y) {
            return false;   // o clique passa para o que está embaixo (o botão "Jogar novamente")
        }

        void comemorar() {
            pedacos.clear();
            quadros = 0;
            setVisible(true);
            relogio.restart();
        }

        void parar() {
            relogio.stop();
            pedacos.clear();
            setVisible(false);
        }

        private void jato(boolean esquerda) {
            for (int i = 0; i < 6; i++) {
                Pedaco p = new Pedaco();
                p.x = esquerda ? 0 : getWidth();
                p.y = getHeight() * 0.9;
                double graus = 55 + sorteio.nextDouble() * 30;           // ângulo de saída, para cima e para dentro
                double v = 15 + sorteio.nextDouble() * 12;
                double rad = Math.toRadians(graus);
                p.vx = (esquerda ? 1 : -1) * Math.cos(rad) * v;
                p.vy = -Math.sin(rad) * v;
                p.ang = sorteio.nextDouble() * Math.PI * 2;
                p.vang = (sorteio.nextDouble() - 0.5) * 0.5;
                p.w = 6 + sorteio.nextInt(7);
                p.h = 10 + sorteio.nextInt(8);
                p.cor = CORES[sorteio.nextInt(CORES.length)];
                pedacos.add(p);
            }
        }

        private void passo() {
            quadros++;
            if (quadros <= 50) {            // cerca de 1,2 s de jatos
                jato(true);
                jato(false);
            }
            for (java.util.Iterator<Pedaco> it = pedacos.iterator(); it.hasNext(); ) {
                Pedaco p = it.next();
                p.vy += 0.45;               // gravidade
                p.vx *= 0.985;
                p.vy *= 0.985;
                p.x += p.vx;
                p.y += p.vy;
                p.ang += p.vang;
                if (p.y > getHeight() + 30) {
                    it.remove();
                }
            }
            if (quadros > 50 && pedacos.isEmpty()) {
                parar();
                return;
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (Pedaco p : pedacos) {
                java.awt.geom.AffineTransform antigo = g2.getTransform();
                g2.translate(p.x, p.y);
                g2.rotate(p.ang);
                g2.setColor(p.cor);
                g2.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
                g2.setTransform(antigo);
            }
            g2.dispose();
        }
    }

    /** Painel branco de cantos bem arredondados. */
    private static final class PainelCartao extends JPanel {
        PainelCartao() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BRANCO);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 34, 34);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Aviso "Tempo esgotado!" na frente da pergunta: escurece o fundo e mostra um cartão no meio. */
    private static final class Sobreposicao extends JComponent {
        Sobreposicao() {
            // engole os cliques enquanto o aviso está na tela
            addMouseListener(new MouseAdapter() { });
            addMouseMotionListener(new MouseAdapter() { });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(new Color(0, 0, 0, 170));
            g2.fillRect(0, 0, getWidth(), getHeight());

            int cw = Math.min(340, getWidth() - 40), ch = 210;
            int x = (getWidth() - cw) / 2, y = (getHeight() - ch) / 2;
            g2.setColor(BRANCO);
            g2.fillRoundRect(x, y, cw, ch, 30, 30);

            g2.setColor(ERRO_TEXTO);
            desenharRelogio(g2, x + (cw - 56) / 2, y + 22, 56);

            g2.setColor(TEXTO);
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
            FontMetrics fm = g2.getFontMetrics();
            String t1 = "Tempo esgotado!";
            g2.drawString(t1, x + (cw - fm.stringWidth(t1)) / 2, y + 122);

            g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
            fm = g2.getFontMetrics();
            g2.setColor(TEXTO_SUAVE);
            String t2 = "A vez passa para o adversário.";
            g2.drawString(t2, x + (cw - fm.stringWidth(t2)) / 2, y + 156);
            g2.dispose();
        }
    }

    /** Cartão de um jogador: nome, as 5 estrelas e, embaixo de cada estrela conquistada, o emoji da categoria. */
    private static final class CartaoJogador extends JPanel {
        private final JLabel nome = new JLabel(" ");
        private final JLabel[] estrelas = new JLabel[TOTAL_ESTRELAS];
        private final IconeCategoria[] icones = new IconeCategoria[TOTAL_ESTRELAS];
        private boolean daVez;

        CartaoJogador() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(8, 12, 8, 12));
            setPreferredSize(new Dimension(100, 104));
            nome.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
            nome.setForeground(TEXTO);
            nome.setAlignmentX(Component.LEFT_ALIGNMENT);
            add(nome);
            add(Box.createVerticalStrut(2));

            JPanel grade = new JPanel(new GridLayout(2, TOTAL_ESTRELAS, 0, 0));
            grade.setOpaque(false);
            grade.setAlignmentX(Component.LEFT_ALIGNMENT);
            for (int i = 0; i < TOTAL_ESTRELAS; i++) {
                estrelas[i] = new JLabel("☆", SwingConstants.CENTER);
                estrelas[i].setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
                grade.add(estrelas[i]);
            }
            for (int i = 0; i < TOTAL_ESTRELAS; i++) {
                icones[i] = new IconeCategoria(TEMA_PADRAO, 24);
                icones[i].setVisible(false);
                JPanel celula = new JPanel(new GridBagLayout());   // centraliza o ícone embaixo da estrela
                celula.setOpaque(false);
                celula.add(icones[i]);
                grade.add(celula);
            }
            add(grade);
        }

        void atualizar(String nomeJogador, List<String> conquistadas, boolean voce, boolean vez) {
            this.daVez = vez;
            nome.setText(nomeJogador + (voce ? " (você)" : "") + (vez ? "  ▶" : ""));
            for (int i = 0; i < TOTAL_ESTRELAS; i++) {
                boolean tem = i < conquistadas.size();
                estrelas[i].setText(tem ? "★" : "☆");
                estrelas[i].setForeground(tem ? OURO : new Color(0xAAAAAA));
                icones[i].setVisible(tem);
                if (tem) {
                    icones[i].setTema(tema(conquistadas.get(i)));
                }
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(daVez ? BRANCO : new Color(255, 255, 255, 170));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            if (daVez) {
                g2.setColor(new Color(0x222222));
                g2.setStroke(new BasicStroke(3f));
                g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 18, 18);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Botão com cantos arredondados e cores próprias (igual em qualquer sistema).
     * Nas alternativas, o texto é quebrado em linhas e centralizado.
     */
    static final class BotaoArredondado extends JButton {
        enum Estado { NORMAL, ESCOLHIDA, CERTA, ERRADA }

        private final Color fundo, texto, borda;
        private Estado estado = Estado.NORMAL;
        private String bruto;   // texto original, quando o botão quebra linhas

        BotaoArredondado(String rotulo, Color fundo, Color texto, Color borda) {
            super(rotulo);
            this.fundo = fundo;
            this.texto = texto;
            this.borda = borda;
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setForeground(texto);
            setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            setMargin(new Insets(10, 18, 10, 18));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setRolloverEnabled(true);
        }

        /** Texto que quebra em várias linhas conforme a largura do botão (alternativas compridas). */
        void setTextoQuebrado(String t) {
            this.bruto = t;
            repaint();
        }

        Estado estado() { return estado; }

        void destacar() { estado = Estado.ESCOLHIDA; repaint(); }
        void restaurar() { estado = Estado.NORMAL; repaint(); }
        void marcar(boolean certa) { estado = certa ? Estado.CERTA : Estado.ERRADA; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            Color c = fundo;
            Color cor = texto;
            switch (estado) {
                case ESCOLHIDA: c = new Color(0x3B3B3B); cor = BRANCO; break;
                case CERTA: c = OK; cor = BRANCO; break;
                case ERRADA: c = ERRO; cor = BRANCO; break;
                default:
                    if (!isEnabled()) {
                        cor = new Color(0x777777);
                    } else if (getModel().isPressed()) {
                        c = fundo.darker();
                    } else if (getModel().isRollover()) {
                        c = bruto != null ? new Color(0xEDE7FF) : fundo.brighter();
                    }
            }
            // sombra embaixo, como nos botões de jogo
            g2.setColor(new Color(0, 0, 0, 45));
            g2.fillRoundRect(0, 3, getWidth() - 1, getHeight() - 4, 16, 16);
            g2.setColor(c);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 4, 16, 16);
            if (borda != null) {
                g2.setColor(borda);
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(0, 0, getWidth() - 2, getHeight() - 5, 16, 16);
            }

            if (bruto != null) {
                g2.setFont(getFont());
                g2.setColor(cor);
                FontMetrics fm = g2.getFontMetrics();
                int pad = 18;
                List<String> linhas = quebrar(bruto, fm, getWidth() - 2 * pad);
                int altura = linhas.size() * fm.getHeight();
                int y = (getHeight() - 4 - altura) / 2 + fm.getAscent();
                for (String linha : linhas) {
                    g2.drawString(linha, (getWidth() - fm.stringWidth(linha)) / 2, y);
                    y += fm.getHeight();
                }
                g2.dispose();
                return;
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}