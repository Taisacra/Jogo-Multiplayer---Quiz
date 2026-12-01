package server;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import common.dto.EntradaDTO;
import common.dto.PerguntaDTO;
import common.dto.PlacarDTO;
import common.dto.ResultadoRespostaDTO;
import common.exception.*;
import common.remote.ClienteCallback;
import common.remote.QuizRemote;
import model.Jogador;
import model.Partida;
import service.PartidaListener;
import service.PartidaService;

/**
 * Objeto remoto do jogo: é a "porta de entrada" que os clientes enxergam pela rede.
 *
 *extends UnicastRemoteObject: Torna o objeto exportável: abre o socket e escuta chamadas.
 *implements QuizRemote: Cumpre o contrato remoto: os métodos que o cliente enxerga.
 * implements PartidaListener: Ela também escuta eventos do PartidaService (placar mudou, partida acabou) para poder avisar os clientes.
 *
 *
 */

public class QuizRemoteImpl extends UnicastRemoteObject implements QuizRemote, PartidaListener{

    private static final long serialVersionUID = 1L;

    //Porta fixa do objeto remoto
    public static final int PORTA_OBJETO = 1100;

    private final PartidaService service = new PartidaService(); //Regras do jogo

    //Guarda o 1º jogador enquanto aguarda o 2º.
    private static final class Espera{
        final String nome;
        final ClienteCallback callback;

        Espera (String nome, ClienteCallback callback){
            this.nome = nome;
            this.callback = callback;
        }

    }

    //Nome do 1o jogador -- null se ninguem espera
    private Espera espera;

    /**Callbacks é um Stub do cliente ClienteCallbackImpl
    o Stub guarda : IP da máquina do cliente; Porta 1101; Identificador do objeto (gerado pelo RMI)*/
    private final transient Map<Integer, Map<Integer, ClienteCallback>> callbacks = new ConcurrentHashMap<>();

    //Uma thread por partida para enviar os avisos.
    private final transient Map<Integer, ExecutorService> notificadores = new ConcurrentHashMap<>();

    public QuizRemoteImpl() throws RemoteException{
        super(PORTA_OBJETO); // exporta na porta 1100
        service.setOuvinte(this); // o service avisa quando algo acontecere quem decide como avisar ao cliente é a classe QuizRemoteImpl
    }

    //Entrada: 
    @Override
    public EntradaDTO entrarNaPartida(String nomeJogador, ClienteCallback callback) throws QuizException {
        return proteger(() -> processarEntrada(nomeJogador, callback));
    }

    private EntradaDTO processarEntrada(String nomeJogador, ClienteCallback callback) throws QuizException {

        String nome = validarNome(nomeJogador);
        if (callback == null) {
            throw new DadosInvalidosException();
        }
        Espera novo = new Espera(nome, callback);

        while (true) {

            Espera primeiro;

            synchronized (this) {
                if (espera == null) {
                    // Ninguém esperando: este jogador é o 1º. O aviso de início chegará por callback.
                    espera = novo;
                    return new EntradaDTO(0, 1, false);
                }
                primeiro = espera; // retira o 1º da fila
                espera = null;
            }

            // Fora do bloqueio (a chamada é de rede): confere se o 1º ainda está conectado
            if (estaConectado(primeiro.callback)) {
                return iniciarPartida(primeiro, novo);
            }
            // O 1º sumiu enquanto esperava: descarta e tenta de novo (este jogador pode virar o 1º)
            System.out.println("Jogador \"" + primeiro.nome + "\" saiu da fila sem avisar e foi descartado.");
        }
    }


    private EntradaDTO iniciarPartida(Espera primeiro, Espera segundo) throws QuizException {
        Partida partida = service.criarPartida(primeiro.nome, segundo.nome);
        int partidaId = partida.getIdPartida();

        Map<Integer, ClienteCallback> daPartida = new ConcurrentHashMap<>();
        daPartida.put(1, primeiro.callback); // quem entrou primeiro é o jogador 1
        daPartida.put(2, segundo.callback);
        callbacks.put(partidaId, daPartida);

        System.out.println("Partida " + partidaId + " criada: " + primeiro.nome + " x " + segundo.nome
                + ". Quem começa: " + partida.getJogadorDaVez().getNome());

        // Os dois recebem partidaIniciada e depois o 1º placar, por callback e nessa ordem
        executorDa(partidaId).execute(() -> avisarInicio(partidaId));

        return new EntradaDTO(partidaId, 2, true);
    }

    //Repassa para o service (cada chamada passa pelo proteger)

    @Override
    public PerguntaDTO getPerguntaAtual(int partidaId, int jogadorId) throws QuizException {
        return proteger(() -> service.getPerguntaAtual(partidaId, jogadorId));
    }

    @Override
    public ResultadoRespostaDTO responder(int partidaId, int jogadorId, int perguntaId, char alternativa) throws QuizException {
        return proteger(() -> service.responder(partidaId, jogadorId, perguntaId, alternativa));
    }

    @Override
    public PlacarDTO getPlacar(int partidaId) throws QuizException {
        return proteger(() -> service.getPlacar(partidaId));
    }

    @Override
    public boolean isFinalizada(int partidaId) throws QuizException {
        return proteger(() -> service.isFinalizada(partidaId));
    }

    @Override
    public String getVencedor(int partidaId) throws QuizException {
        return proteger(() -> {
            Jogador vencedor = service.getVencedor(partidaId);
            return vencedor == null ? null : vencedor.getNome();
        });
    }

    @Override
    public void ping(int partidaId, int jogadorId) throws QuizException {
        protegerSemRetorno(() -> service.registrarSinal(partidaId, jogadorId));
    }

    @Override
    public void sairDaPartida(int partidaId, int jogadorId) throws QuizException {
        protegerSemRetorno(() -> service.sairDaPartida(partidaId, jogadorId));
    }

    @Override
    public String getMotivoFim(int partidaId) throws QuizException {
        return proteger(() -> service.getMotivoFim(partidaId));
    }

    //Tratador central de erros toda chamada retmota passa por ele

    /** Uma chamada ao service que devolve um valor e pode lançar erro de regra do jogo. */
    @FunctionalInterface
    private interface Chamada<T> {
        T executar() throws QuizException;
    }

    /** Uma chamada ao service que não devolve nada (void). */
    @FunctionalInterface
    private interface ChamadaSemRetorno {
        void executar() throws QuizException;
    }

    /**
     * Toda chamada remota passa por aqui:
     *  - deu certo: devolve o valor;
     *  - erro de regra do jogo (QuizException): segue para o cliente como está;
     *  - qualquer outra falha (banco fora do ar, bug): vai para o log do SERVIDOR com a pilha completa,
     *    e o cliente recebe só uma ErroInternoException genérica, sem detalhe interno.
     */
    private <T> T proteger(Chamada<T> chamada) throws QuizException {
        try {
            return chamada.executar();
        } catch (QuizException e) {
            throw e;
        } catch (RuntimeException e) {
            System.err.println("Erro inesperado no servidor:");
            e.printStackTrace();
            throw new ErroInternoException();
        }
    }

    private void protegerSemRetorno(ChamadaSemRetorno chamada) throws QuizException {
        proteger(() -> {
            chamada.executar();
            return null;
        });
    }

    //Eventos do Service callbacks
    //Chamados de DENTRO do bloqueio do service: só enfileiram e voltam na hora.

    @Override
    public void placarAtualizado(int partidaId) {
        try {
            executorDa(partidaId).execute(() -> enviarPlacar(partidaId));
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void partidaEncerrada(int partidaId) {
        ExecutorService executor = notificadores.remove(partidaId);
        if (executor == null) {
            return; // nenhum cliente foi registrado (ex.: a partida terminou ao ser criada)
        }
        try {
            executor.execute(() -> enviarFim(partidaId));
            executor.shutdown(); // conclui o que já está na fila (inclusive o aviso de fim) e encerra
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    /***
     * Manda partidaIniciada aos dois, depois o 1º placar.
     */

    private void avisarInicio(int partidaId) {
        Map<Integer, ClienteCallback> daPartida = callbacks.get(partidaId);
        if (daPartida == null) {
            return;
        }
        for (Map.Entry<Integer, ClienteCallback> jogador : daPartida.entrySet()) {
            try {
                jogador.getValue().partidaIniciada(partidaId, jogador.getKey());
            } catch (RemoteException e) {
                falhaNoCallback(partidaId, jogador.getKey());
            }
        }
        enviarPlacar(partidaId);
    }

    /***
     * Busca o placar no service e manda a ambos.
     */

    private void enviarPlacar(int partidaId) {
        Map<Integer, ClienteCallback> daPartida = callbacks.get(partidaId);
        if (daPartida == null) {
            return;
        }
        PlacarDTO placar;
        try {
            placar = service.getPlacar(partidaId);
        } catch (QuizException e) {
            System.out.println("Placar não enviado (partida " + partidaId + "): " + e.getMessage());
            return;
        }
        for (Map.Entry<Integer, ClienteCallback> jogador : daPartida.entrySet()) {
            try {
                jogador.getValue().placarAtualizado(partidaId, placar);
            } catch (RemoteException e) {
                falhaNoCallback(partidaId, jogador.getKey());
            }
        }
    }

    /**
     * Manda partidaEncerrada (com placar final, vencedor e motivo) e remove os callbacks da partida.
     */
    private void enviarFim(int partidaId) {
        Map<Integer, ClienteCallback> daPartida = callbacks.remove(partidaId);
        if (daPartida == null) {
            return;
        }
        PlacarDTO placar;
        String motivo;
        try {
            placar = service.getPlacar(partidaId);
            motivo = service.getMotivoFim(partidaId);
        } catch (QuizException e) {
            System.out.println("Aviso de fim não enviado (partida " + partidaId + "): " + e.getMessage());
            return;
        }
        Jogador vencedor = service.getVencedor(partidaId);
        String nomeVencedor = vencedor == null ? null : vencedor.getNome();

        for (ClienteCallback callback : daPartida.values()) {
            try {
                // o placar final vai junto: um placarAtualizado separado faria o cliente da vez pedir pergunta
                callback.partidaEncerrada(partidaId, placar, nomeVencedor, motivo);
            } catch (RemoteException e) {
                // a partida já terminou; quem não responde simplesmente não fica sabendo
            }
        }
    }

    /**
     * Se um cliente não atende (RemoteException), considera-o desconectado,
     * remove o callback e chama sairDaPartida, dando a vitória ao adversário.
     */
    private void falhaNoCallback(int partidaId, int jogadorId) {
        Map<Integer, ClienteCallback> daPartida = callbacks.get(partidaId);
        if (daPartida != null) {
            daPartida.remove(jogadorId);
        }
        System.out.println("Jogador " + jogadorId + " da partida " + partidaId
                + " não respondeu ao callback: desconectado.");
        try {
            service.sairDaPartida(partidaId, jogadorId);
        } catch (QuizException e) {
            // partida inexistente ou já encerrada: nada a fazer
        }
    }


    //Métodos de apoio

    private ExecutorService executorDa(int partidaId) {
        return notificadores.computeIfAbsent(partidaId, id -> Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "notificador-partida-" + id);
            t.setDaemon(true); // não impede a JVM de encerrar
            return t;
        }));
    }

    private static boolean estaConectado(ClienteCallback callback) {
        try {
            callback.verificarConexao();
            return true;
        } catch (RemoteException e) {
            return false;
        }
    }

    private static String validarNome(String nome) throws DadosInvalidosException {
        if (nome == null || nome.trim().isEmpty()) {
            throw new DadosInvalidosException();
        }
        return nome.trim();
    }

}