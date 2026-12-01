package service;

/**
 * Ouvinte dos eventos de uma partida.
 */
public interface PartidaListener {

    /** O estado da partida mudou (placar, vez, rodada) e ela continua em andamento. */
    void placarAtualizado(int partidaId);

    /** A partida terminou (vitória, derrota por falta de perguntas ou desconexão). */
    void partidaEncerrada(int partidaId);
}