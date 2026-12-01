package client;

import common.dto.EntradaDTO;
import common.dto.PerguntaDTO;
import common.dto.PlacarDTO;
import common.dto.ResultadoRespostaDTO;
import common.exception.QuizException;
import common.remote.QuizRemote;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lógica do cliente: fala com o servidor, recebe os avisos (callback) e manda a tela se atualizar.
 *
 * Duas regras de ouro:
 *  1. NENHUMA chamada ao servidor roda na thread do Swing (EDT): elas vão para a thread "cliente-rede".
 *     Se rodassem na EDT, a janela congelaria enquanto o servidor responde.
 *  2. Tudo que mexe na tela roda na EDT. Os avisos do servidor já chegam nela (ClienteCallbackImpl usa
 *     invokeLater), e os resultados das chamadas de rede voltam para ela também.
 *
 * O servidor decide tudo (de quem é a vez, se a resposta está certa, se o tempo acabou). O cliente só
 * mostra o estado e envia as escolhas do jogador. A contagem regressiva daqui é só para exibição.
 */
public class                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              ControladorCliente implements OuvinteDoJogo {

    public static final int SEGUNDOS_POR_PERGUNTA = 15;
    private static final int INTERVALO_PING_MS = 2000;   // o servidor desconecta quem fica 10 s sem sinal

    private final Tela tela;

    private final ExecutorService rede = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cliente-rede");
        t.setDaemon(true);
        return t;
    });

    // Lidos também pelas threads de rede
    private volatile QuizRemote servidor;
    private volatile ClienteCallbackImpl callback;
    private volatile int partidaId = 0;
    private volatile int jogadorId = 0;
    private volatile boolean encerrado = true;   // true = não há partida em curso

    // Só mexem na EDT
    private String nome = "";
    private int versao = 0;          // cada placar novo aumenta; descarta respostas de pedidos antigos
    private int perguntaId = -1;     // pergunta exibida e ainda respondível (-1 = nenhuma)
    private boolean pingIniciado = false;
    private Timer contagem;

    public ControladorCliente(Tela tela) {
        this.tela = tela;
    }

    // ------------------------------------------------------------------ entrada

    /** Conecta ao servidor e entra na fila. Chamado na EDT. */
    public void conectar(String nomeJogador, String ipServidor, String ipDestaMaquina, int portaCallback) {
        reiniciar();
        this.nome = nomeJogador;
        this.encerrado = false;
        tela.definirStatus("Conectando ao servidor...");

        rede.execute(() -> {
            ClienteCallbackImpl novo = null;
            try {
                // Em duas máquinas, o servidor precisa saber o IP deste computador. Antes de criar o callback.
                if (ipDestaMaquina != null && !ipDestaMaquina.isBlank()) {
                    ClienteCallbackImpl.definirIpLocal(ipDestaMaquina.trim());
                }
                QuizRemote remoto = (QuizRemote) LocateRegistry.getRegistry(ipServidor.trim(), 1099).lookup("QuizRemote");
                novo = new ClienteCallbackImpl(portaCallback, this);
                servidor = remoto;
                callback = novo;

                EntradaDTO entrada = remoto.entrarNaPartida(nomeJogador, novo);
                SwingUtilities.invokeLater(() -> aposEntrar(entrada));
            } catch (QuizException e) {
                falhaAoEntrar(novo, e.getMessage());
            } catch (NotBoundException e) {
                falhaAoEntrar(novo, "O servidor está no ar, mas o serviço do QUIZ não foi encontrado.");
            } catch (Exception e) {
                falhaAoEntrar(novo, mensagemAmigavel(e));
            }
        });
    }

    private void falhaAoEntrar(ClienteCallbackImpl criado, String mensagem) {
        liberar(criado);
        SwingUtilities.invokeLater(() -> {
            encerrado = true;
            tela.mostrarLogin(mensagem);
        });
    }

    private void aposEntrar(EntradaDTO entrada) {
        if (encerrado) {
            return;
        }
        jogadorId = entrada.getJogadorId();
        if (entrada.isPartidaIniciada()) {
            // Fui o 2º a entrar: a partida já existe (o aviso por callback chega junto)
            partidaId = entrada.getPartidaId();
            iniciarPing();
        } else if (partidaId == 0) {
            tela.mostrarEspera(nome);
        }
    }

    // ------------------------------------------------------------------ avisos do servidor (EDT)

    @Override
    public void partidaIniciada(int partidaId, int jogadorId) {
        if (encerrado) {
            return;
        }
        this.partidaId = partidaId;
        this.jogadorId = jogadorId;
        tela.definirStatus("Partida " + partidaId + " iniciada.");
        iniciarPing();
    }

    @Override
    public void placarAtualizado(int partidaId, PlacarDTO placar) {
        if (encerrado) {
            return;
        }
        versao++;
        tela.mostrarPlacar(placar, jogadorId);

        if (placar.getJogadorDaVezId() == jogadorId) {
            tela.definirStatus("Sua vez!");
            buscarPergunta(versao);
        } else {
            pararContagem();
            perguntaId = -1;
            tela.esconderPergunta("Vez de " + placar.getNomeJogadorDaVez() + ". Aguarde a jogada do adversário...");
            tela.definirStatus("Vez de " + placar.getNomeJogadorDaVez());
        }
    }

    @Override
    public void partidaEncerrada(int partidaId, PlacarDTO placarFinal, String vencedor, String motivo) {
        if (encerrado) {
            return;
        }
        encerrado = true;
        pararContagem();
        perguntaId = -1;
        // Compara pelo nome. (Se os dois jogadores tiverem o MESMO nome não dá para distinguir: use nomes diferentes.)
        boolean venceu = vencedor != null && vencedor.equals(nome);
        tela.mostrarPlacar(placarFinal, jogadorId);
        tela.mostrarFim(venceu, vencedor, motivo, placarFinal);
        liberar(callback);
    }

    // ------------------------------------------------------------------ ações do jogador

    /** O jogador clicou numa alternativa (A=0 ... D=3). Chamado na EDT. */
    public void responder(char alternativa) {
        if (encerrado || perguntaId < 0) {
            return;
        }
        final int pergunta = perguntaId;
        perguntaId = -1;                 // evita enviar duas respostas da mesma pergunta (duplo clique)
        pararContagem();
        tela.bloquearAlternativas();

        final int partida = partidaId, jogador = jogadorId;
        rede.execute(() -> {
            try {
                ResultadoRespostaDTO r = servidor.responder(partida, jogador, pergunta, alternativa);
                // Só o feedback: a PRÓXIMA pergunta (ou a troca de vez) chega pelo aviso de placar.
                SwingUtilities.invokeLater(() -> {
                    if (!encerrado) {
                        tela.mostrarFeedback(r.getMensagem(), r.isAcertou());
                    }
                });
            } catch (QuizException e) {
                SwingUtilities.invokeLater(() -> {
                    if (!encerrado) {
                        tela.mostrarFeedback(e.getMessage(), false);
                    }
                });
            } catch (RemoteException e) {
                perdeuConexao(e);
            }
        });
    }

    /** O jogador quer jogar de novo depois do fim. */
    public void novaPartida() {
        reiniciar();
        tela.mostrarLogin(null);
    }

    /** Id do jogador deste cliente (1 ou 2; 0 se ainda não entrou). */
    public int meuJogadorId() {
        return jogadorId;
    }

    /** Há uma partida em curso (o jogador perderia ao fechar a janela)? */
    public boolean partidaEmAndamento() {
        return !encerrado && partidaId != 0;
    }

    /**
     * Avisa o servidor que o jogador saiu (o adversário vence). BLOQUEIA até a resposta: chame fora da EDT,
     * por exemplo na thread que vai chamar System.exit.
     */
    public void sairDaPartida() {
        QuizRemote s = servidor;
        if (!encerrado && partidaId != 0 && s != null) {
            try {
                s.sairDaPartida(partidaId, jogadorId);
            } catch (Exception e) {
                // o servidor pode já estar fora do ar; sair é o objetivo mesmo assim
            }
        }
        encerrado = true;
    }

    // ------------------------------------------------------------------ internos

    private void buscarPergunta(int versaoDoPedido) {
        tela.esconderPergunta("Sua vez! Carregando a pergunta...");
        final int partida = partidaId, jogador = jogadorId;
        rede.execute(() -> {
            try {
                PerguntaDTO p = servidor.getPerguntaAtual(partida, jogador);
                SwingUtilities.invokeLater(() -> {
                    // Se chegou outro placar nesse meio tempo, esta pergunta já não vale
                    if (encerrado || versaoDoPedido != versao) {
                        return;
                    }
                    perguntaId = p.getId();
                    tela.mostrarPergunta(p);
                    iniciarContagem(p.getSegundosRestantes());
                });
            } catch (QuizException e) {
                // Ex.: a vez mudou ou a partida acabou enquanto o pedido viajava. Um novo aviso corrige a tela.
                SwingUtilities.invokeLater(() -> {
                    if (!encerrado && versaoDoPedido == versao) {
                        tela.definirStatus(e.getMessage());
                    }
                });
            } catch (RemoteException e) {
                perdeuConexao(e);
            }
        });
    }

    private void iniciarContagem(int segundos) {
        pararContagem();
        final long prazo = System.nanoTime() + segundos * 1_000_000_000L;
        tela.atualizarContagem(segundos, SEGUNDOS_POR_PERGUNTA);
        contagem = new Timer(200, e -> {
            long restanteNs = prazo - System.nanoTime();
            int s = (int) Math.max(0, Math.ceil(restanteNs / 1e9));
            tela.atualizarContagem(s, SEGUNDOS_POR_PERGUNTA);
            if (restanteNs <= 0) {
                pararContagem();
                if (perguntaId >= 0) {   // o servidor é quem passa a vez; aqui só travamos os botões
                    perguntaId = -1;
                    tela.bloquearAlternativas();
                    tela.mostrarFeedback("Tempo esgotado! Aguardando o servidor...", false);
                }
            }
        });
        contagem.start();
    }

    private void pararContagem() {
        if (contagem != null) {
            contagem.stop();
            contagem = null;
        }
    }

    /** Sinal de vida: a cada 2 s, o tempo todo (inclusive quando não é a vez). Roda numa thread própria. */
    private void iniciarPing() {
        if (pingIniciado) {
            return;
        }
        pingIniciado = true;
        Thread t = new Thread(() -> {
            try {
                while (!encerrado) {
                    servidor.ping(partidaId, jogadorId);
                    Thread.sleep(INTERVALO_PING_MS);
                }
            } catch (RemoteException e) {
                perdeuConexao(e);
            } catch (QuizException | InterruptedException e) {
                // partida inexistente/encerrada: nada a fazer
            }
        }, "cliente-ping");
        t.setDaemon(true);
        t.start();
    }

    /** Qualquer thread pode chamar: o servidor não responde mais. */
    private void perdeuConexao(Exception e) {
        SwingUtilities.invokeLater(() -> {
            if (encerrado) {
                return;
            }
            encerrado = true;
            pararContagem();
            perguntaId = -1;
            liberar(callback);
            tela.mostrarLogin("Conexão com o servidor perdida. " + mensagemAmigavel(e));
        });
    }

    private void reiniciar() {
        pararContagem();
        liberar(callback);
        callback = null;
        servidor = null;
        partidaId = 0;
        jogadorId = 0;
        versao = 0;
        perguntaId = -1;
        pingIniciado = false;
        encerrado = true;
    }

    /** Fecha o objeto de callback (e a porta) depois de um instante, para o último aviso terminar de ser entregue. */
    private void liberar(ClienteCallbackImpl cb) {
        if (cb == null) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(1000);
                UnicastRemoteObject.unexportObject(cb, true);
            } catch (Exception e) {
                // já estava fechado
            }
        });
        t.setDaemon(true);
        t.start();
    }

    static String mensagemAmigavel(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException) {
                return "Não foi possível conectar. Confira o IP do servidor, se ele está no ar e se o firewall libera as portas 1099 e 1100.";
            }
            if (t instanceof UnknownHostException) {
                return "Endereço do servidor não encontrado. Confira o IP digitado.";
            }
        }
        return "O servidor não está respondendo.";
    }
}
