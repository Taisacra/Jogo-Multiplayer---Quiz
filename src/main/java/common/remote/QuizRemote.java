package common.remote;

import common.dto.EntradaDTO;
import common.dto.PerguntaDTO;
import common.dto.PlacarDTO;
import common.dto.ResultadoRespostaDTO;
import common.exception.QuizException;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface QuizRemote extends Remote {

    EntradaDTO entrarNaPartida(String nomeJogador, ClienteCallback callback) throws RemoteException, QuizException;

    PerguntaDTO getPerguntaAtual(int partidaId, int jogadorId) throws RemoteException, QuizException;

    ResultadoRespostaDTO responder(int partidaId, int jogadorId, int perguntaId, char alternativa)
            throws RemoteException, QuizException;

    PlacarDTO getPlacar(int partidaId) throws RemoteException, QuizException;

    boolean isFinalizada(int partidaId) throws RemoteException, QuizException;

    String getVencedor(int partidaId) throws RemoteException, QuizException;

    void ping(int partidaId, int jogadorId) throws RemoteException, QuizException;

    void sairDaPartida(int partidaId, int jogadorId) throws RemoteException, QuizException;

    String getMotivoFim(int partidaId) throws RemoteException, QuizException;
}