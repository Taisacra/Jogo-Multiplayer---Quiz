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
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/**
 * Janela única do jogo, com duas "cartas": a entrada (nome e servidor) e a partida.
 * Não tem lógica de jogo: só desenha o que o ControladorCliente manda (interface Tela)
 * e repassa os cliques para ele.
 */
public class JanelaQuiz extends JFrame implements Tela {

    private static final int TOTAL_ESTRELAS = 5;

    // Cores
    static final Color FUNDO = new Color(0xF3F5FA);
    static final Color TOPO = new Color(0x1D2B4F);
    static final Color DESTAQUE = new Color(0x4C6EF5);
    static final Color TEXTO = new Color(0x1F2937);
    static final Color TEXTO_SUAVE = new Color(0x6B7280);
    static final Color BRANCO = Color.WHITE;
    static final Color BORDA = new Color(0xD5DAE5);
    static final Color OK = new Color(0x1F9D55);
    static final Color ERRO = new Color(0xD64545);
    static final Color OURO = new Color(0xF2A900);

    private static final Font FONTE = new Font(Font.SANS_SERIF, Font.PLAIN, 14);

    private final ControladorCliente controlador = new ControladorCliente(this);

    private final CardLayout cartas = new CardLayout();
    private final JPanel raiz = new JPanel(cartas);

    // ---- entrada ----
    private final JTextField campoNome = new JTextField();
    private final JTextField campoServidor = new JTextField("localhost");
    private final JTextField campoIpLocal = new JTextField();
    private final JTextField campoPorta = new JTextField(String.valueOf(ClienteCallbackImpl.PORTA_PADRAO));
    private final BotaoArredondado botaoEntrar = new BotaoArredondado("Entrar", DESTAQUE, BRANCO, null);
    private final JLabel erroLogin = new JLabel(" ");

    // ---- partida ----
    private final CartaoJogador cartao1 = new CartaoJogador();
    private final CartaoJogador cartao2 = new CartaoJogador();
    private final CardLayout cartasCentro = new CardLayout();
    private final JPanel centro = new JPanel(cartasCentro);
    private final JLabel mensagemCentro = new JLabel("", SwingConstants.CENTER);
    private final JLabel rotuloCategoria = new JLabel(" ");
    private final JTextArea enunciado = new JTextArea();
    private final BotaoArredondado[] alternativas = new BotaoArredondado[4];
    private final JProgressBar barra = new JProgressBar(0, ControladorCliente.SEGUNDOS_POR_PERGUNTA);
    private final JLabel rotuloTempo = new JLabel(" ", SwingConstants.RIGHT);
    private final JLabel feedback = new JLabel(" ", SwingConstants.CENTER);
    // O aviso da resposta some sozinho: depois de alguns segundos ele já não descreve o que está na tela
    private final Timer expirarFeedback = new Timer(4000, e -> feedback.setText(" "));
    private final JLabel rodape = new JLabel(" ");
    private final JLabel tituloFim = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel subtituloFim = new JLabel(" ", SwingConstants.CENTER);
    private final BotaoArredondado botaoNova = new BotaoArredondado("Jogar novamente", DESTAQUE, BRANCO, null);

    public JanelaQuiz() {
        super("QUIZ");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { fecharJanela(); }
        });

        raiz.add(construirLogin(), "login");
        raiz.add(construirJogo(), "jogo");
        setContentPane(raiz);
        instalarAtalhos();

        setMinimumSize(new Dimension(760, 620));
        setSize(860, 680);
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
        JPanel fundo = new JPanel(new GridBagLayout());
        fundo.setBackground(FUNDO);

        JPanel cartao = new JPanel();
        cartao.setLayout(new BoxLayout(cartao, BoxLayout.Y_AXIS));
        cartao.setBackground(BRANCO);
        cartao.setBorder(new CompoundBorder(new LineBorder(BORDA, 1, true), new EmptyBorder(28, 36, 28, 36)));

        JLabel titulo = rotulo("QUIZ", 40, Font.BOLD, DESTAQUE);
        titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = rotulo("Duelo de perguntas para dois jogadores", 14, Font.PLAIN, TEXTO_SUAVE);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        cartao.add(titulo);
        cartao.add(sub);
        cartao.add(Box.createVerticalStrut(22));

        adicionarCampo(cartao, "Seu nome", campoNome, null);
        adicionarCampo(cartao, "IP do servidor", campoServidor, "Use localhost se o servidor está neste computador.");
        adicionarCampo(cartao, "IP deste computador", campoIpLocal, "Só em rede: o IP desta máquina. Deixe em branco no mesmo computador.");
        adicionarCampo(cartao, "Porta do callback", campoPorta, "Dois clientes no mesmo computador precisam de portas diferentes.");

        erroLogin.setForeground(ERRO);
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

        cartao.setPreferredSize(new Dimension(470, 600));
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
            JLabel d = rotulo("<html><div style='width:360px'>" + escapar(dica) + "</div></html>", 11, Font.PLAIN, TEXTO_SUAVE);
            d.setAlignmentX(Component.LEFT_ALIGNMENT);
            painel.add(Box.createVerticalStrut(3));
            painel.add(d);
        }
        painel.add(Box.createVerticalStrut(12));
    }

    private JComponent construirJogo() {
        JPanel jogo = new JPanel(new BorderLayout(0, 14));
        jogo.setBackground(FUNDO);
        jogo.setBorder(new EmptyBorder(16, 20, 12, 20));

        // placar
        JPanel placar = new JPanel(new GridLayout(1, 2, 14, 0));
        placar.setOpaque(false);
        placar.add(cartao1);
        placar.add(cartao2);
        jogo.add(placar, BorderLayout.NORTH);

        // centro: mensagem | pergunta | fim
        centro.setOpaque(false);
        mensagemCentro.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 20));
        mensagemCentro.setForeground(TEXTO_SUAVE);
        centro.add(mensagemCentro, "msg");
        centro.add(construirPainelPergunta(), "pergunta");
        centro.add(construirPainelFim(), "fim");
        jogo.add(centro, BorderLayout.CENTER);

        // rodapé: tempo, feedback e status
        JPanel sul = new JPanel();
        sul.setOpaque(false);
        sul.setLayout(new BoxLayout(sul, BoxLayout.Y_AXIS));

        JPanel tempo = new JPanel(new BorderLayout(10, 0));
        tempo.setOpaque(false);
        barra.setBorderPainted(false);
        barra.setBackground(new Color(0xE3E7F0));
        barra.setForeground(DESTAQUE);
        barra.setPreferredSize(new Dimension(100, 10));
        barra.setValue(0);
        rotuloTempo.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        rotuloTempo.setForeground(TEXTO);
        rotuloTempo.setPreferredSize(new Dimension(70, 20));
        tempo.add(barra, BorderLayout.CENTER);
        tempo.add(rotuloTempo, BorderLayout.EAST);
        tempo.setAlignmentX(Component.CENTER_ALIGNMENT);
        tempo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));

        feedback.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        feedback.setAlignmentX(Component.CENTER_ALIGNMENT);
        feedback.setBorder(new EmptyBorder(8, 0, 4, 0));

        rodape.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        rodape.setForeground(TEXTO_SUAVE);
        rodape.setAlignmentX(Component.CENTER_ALIGNMENT);

        sul.add(tempo);
        sul.add(feedback);
        sul.add(rodape);
        jogo.add(sul, BorderLayout.SOUTH);
        return jogo;
    }

    private JComponent construirPainelPergunta() {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setOpaque(false);

        JPanel topo = new JPanel();
        topo.setOpaque(false);
        topo.setLayout(new BoxLayout(topo, BoxLayout.Y_AXIS));
        rotuloCategoria.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        rotuloCategoria.setForeground(DESTAQUE);
        rotuloCategoria.setAlignmentX(Component.LEFT_ALIGNMENT);
        enunciado.setEditable(false);
        enunciado.setFocusable(false);
        enunciado.setLineWrap(true);
        enunciado.setWrapStyleWord(true);
        enunciado.setOpaque(false);
        enunciado.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        enunciado.setForeground(TEXTO);
        enunciado.setAlignmentX(Component.LEFT_ALIGNMENT);
        topo.add(rotuloCategoria);
        topo.add(Box.createVerticalStrut(6));
        topo.add(enunciado);
        p.add(topo, BorderLayout.NORTH);

        JPanel grade = new JPanel(new GridLayout(2, 2, 12, 12));
        grade.setOpaque(false);
        for (int i = 0; i < 4; i++) {
            final char letra = (char) ('A' + i);
            BotaoArredondado b = new BotaoArredondado(String.valueOf(letra), BRANCO, TEXTO, BORDA);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 17));
            b.addActionListener(e -> {
                b.destacar();
                controlador.responder(letra);
            });
            alternativas[i] = b;
            grade.add(b);
        }
        p.add(grade, BorderLayout.CENTER);
        return p;
    }

    private JComponent construirPainelFim() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(Box.createVerticalGlue());
        tituloFim.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 46));
        tituloFim.setAlignmentX(Component.CENTER_ALIGNMENT);
        subtituloFim.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
        subtituloFim.setForeground(TEXTO);
        subtituloFim.setAlignmentX(Component.CENTER_ALIGNMENT);
        botaoNova.setAlignmentX(Component.CENTER_ALIGNMENT);
        botaoNova.setMaximumSize(new Dimension(240, 46));
        botaoNova.setPreferredSize(new Dimension(240, 46));
        botaoNova.addActionListener(e -> controlador.novaPartida());
        p.add(tituloFim);
        p.add(Box.createVerticalStrut(10));
        p.add(subtituloFim);
        p.add(Box.createVerticalStrut(28));
        p.add(botaoNova);
        p.add(Box.createVerticalGlue());
        return p;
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
        rotuloCategoria.setText(p.getCategoria() == null ? " " : p.getCategoria().toUpperCase());
        enunciado.setText(p.getEnunciado());
        List<String> alts = p.getAlternativas();
        for (int i = 0; i < 4; i++) {
            alternativas[i].restaurar();
            alternativas[i].setTextoQuebrado((char) ('A' + i) + ")   " + (i < alts.size() ? alts.get(i) : ""));
            alternativas[i].setEnabled(true);
        }
        cartasCentro.show(centro, "pergunta");
    }

    @Override
    public void esconderPergunta(String recado) {
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
        mensagemCentro.setText("<html><div style='text-align:center'>" + escapar(recado) + "</div></html>");
        cartasCentro.show(centro, "msg");
        barra.setValue(0);
        barra.setBackground(FUNDO);
        rotuloTempo.setText(" ");
    }

    @Override
    public void bloquearAlternativas() {
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
    }

    @Override
    public void atualizarContagem(int segundos, int total) {
        barra.setMaximum(total);
        barra.setValue(segundos);
        barra.setBackground(new Color(0xE3E7F0));
        barra.setForeground(segundos <= 5 ? ERRO : DESTAQUE);
        rotuloTempo.setText(segundos + " s");
        rotuloTempo.setForeground(segundos <= 5 ? ERRO : TEXTO);
    }

    @Override
    public void mostrarFeedback(String texto, boolean positivo) {
        feedback.setForeground(positivo ? OK : ERRO);
        feedback.setText(texto == null ? " " : "<html><div style='text-align:center'>" + escapar(texto) + "</div></html>");
        expirarFeedback.setRepeats(false);
        expirarFeedback.restart();
    }

    @Override
    public void mostrarFim(boolean venceu, String vencedor, String motivo, PlacarDTO placarFinal) {
        tituloFim.setText(venceu ? "VITÓRIA!" : "DERROTA");
        tituloFim.setForeground(venceu ? OK : ERRO);
        String texto = motivo != null && !motivo.isBlank() ? motivo
                : vencedor == null ? "Partida encerrada." : (venceu ? "Você conquistou a vitória." : "Vencedor: " + vencedor + ".");
        subtituloFim.setText("<html><div style='text-align:center'>" + escapar(texto) + "</div></html>");
        // no fim ninguem esta "jogando": redesenha os cartoes sem o destaque de vez
        int meu = controlador.meuJogadorId();
        cartao1.atualizar(placarFinal.getNomeJogador1(), placarFinal.getEstrelasJogador1(), meu == 1, false);
        cartao2.atualizar(placarFinal.getNomeJogador2(), placarFinal.getEstrelasJogador2(), meu == 2, false);
        barra.setValue(0);
        barra.setBackground(FUNDO);
        rotuloTempo.setText(" ");
        feedback.setText(" ");
        for (BotaoArredondado b : alternativas) {
            b.setEnabled(false);
        }
        cartasCentro.show(centro, "fim");
        definirStatus("Partida encerrada.");
    }

    @Override
    public void definirStatus(String texto) {
        rodape.setText(texto == null || texto.isBlank() ? " " : texto);
    }

    private void limparPartida() {
        feedback.setText(" ");
        barra.setValue(0);
        barra.setBackground(FUNDO);
        rotuloTempo.setText(" ");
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

    // Acesso para testes (mesmo pacote)
    BotaoArredondado[] alternativas() { return alternativas; }
    String statusRodape() { return rodape.getText(); }
    ControladorCliente controlador() { return controlador; }

    // =====================================================================  componentes

    /** Cartão de um jogador: nome, estrelas e destaque de quem joga. */
    private static final class CartaoJogador extends JPanel {
        private final JLabel nome = new JLabel(" ");
        private final JLabel estrelas = new JLabel(" ");
        private final JLabel categorias = new JLabel(" ");

        CartaoJogador() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(BRANCO);
            nome.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
            nome.setForeground(TEXTO);
            estrelas.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
            estrelas.setForeground(OURO);
            categorias.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            categorias.setForeground(TEXTO_SUAVE);
            add(nome);
            add(Box.createVerticalStrut(4));
            add(estrelas);
            add(Box.createVerticalStrut(2));
            add(categorias);
            setBorder(new CompoundBorder(new LineBorder(BORDA, 1, true), new EmptyBorder(10, 14, 10, 14)));
            setPreferredSize(new Dimension(100, 112));
        }

        void atualizar(String nomeJogador, List<String> conquistadas, boolean voce, boolean daVez) {
            int n = Math.min(TOTAL_ESTRELAS, conquistadas.size());
            nome.setText(nomeJogador + (voce ? "  (você)" : "") + (daVez ? "  ▶ jogando" : ""));
            estrelas.setText("★".repeat(n) + "☆".repeat(TOTAL_ESTRELAS - n) + "   " + n + "/" + TOTAL_ESTRELAS);
            categorias.setText(conquistadas.isEmpty() ? " " : "<html>" + escapar(String.join(" · ", conquistadas)) + "</html>");
            setBorder(new CompoundBorder(new LineBorder(daVez ? DESTAQUE : BORDA, daVez ? 3 : 1, true),
                    new EmptyBorder(daVez ? 8 : 10, daVez ? 12 : 14, daVez ? 8 : 10, daVez ? 12 : 14)));
        }
    }

    /** Botão com cantos arredondados e cores próprias (igual em qualquer sistema). */
    static final class BotaoArredondado extends JButton {
        private final Color fundo, texto, borda;
        private boolean destacado = false;
        private String bruto;   // texto original, quando o botao quebra linhas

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
            // se o botao mudar de tamanho, refaz a quebra de linha do texto
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(java.awt.event.ComponentEvent e) { atualizarHtml(); }
            });
        }

        /** Texto que quebra em varias linhas conforme a largura do botao (alternativas compridas). */
        void setTextoQuebrado(String texto) {
            this.bruto = texto;
            atualizarHtml();
        }

        private void atualizarHtml() {
            repaint();
        }

        /** Quebra o texto em linhas que cabem na largura dada. */
        private java.util.List<String> quebrar(String t, FontMetrics fm, int largura) {
            java.util.List<String> linhas = new java.util.ArrayList<>();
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

        void destacar() { destacado = true; setForeground(BRANCO); atualizarHtml(); repaint(); }
        void restaurar() { destacado = false; setForeground(texto); atualizarHtml(); repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color c = destacado ? DESTAQUE : fundo;
            if (!isEnabled() && !destacado) {
                c = new Color(0xECEFF5);
            } else if (getModel().isPressed()) {
                c = c.darker();
            } else if (getModel().isRollover() && !destacado) {
                c = borda != null ? new Color(0xE8EEFF) : c.brighter();
            }
            g2.setColor(c);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            if (borda != null) {
                g2.setColor(destacado ? DESTAQUE : (isEnabled() ? borda : new Color(0xE0E4EC)));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(0, 0, getWidth() - 2, getHeight() - 2, 16, 16);
            }
            if (bruto != null) {
                g2.setFont(getFont());
                g2.setColor(getForeground());
                FontMetrics fm = g2.getFontMetrics();
                int pad = 22;
                java.util.List<String> linhas = quebrar(bruto, fm, getWidth() - 2 * pad);
                int altura = linhas.size() * fm.getHeight();
                int y = (getHeight() - altura) / 2 + fm.getAscent();
                for (String linha : linhas) {
                    g2.drawString(linha, pad, y);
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