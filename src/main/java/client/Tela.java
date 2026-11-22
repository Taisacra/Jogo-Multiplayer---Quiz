package client;

import common.dto.PerguntaDTO;
import common.dto.PlacarDTO;

/**
 * O que o controlador precisa que a tela saiba fazer. Todos os métodos são chamados na thread do Swing (EDT).
 * Separar isto da janela permite testar a lógica do cliente sem abrir nenhuma janela.
 */
public interface Tela {

    /** Mostra a tela de entrada (nome e servidor). A mensagem, se houver, aparece como aviso de erro. */
    void mostrarLogin(String mensagem);

    /** Entrou na fila e aguarda o adversário. */
    void mostrarEspera(String nomeJogador);

    /** Atualiza o placar (nomes, estrelas e de quem é a vez). */
    void mostrarPlacar(PlacarDTO placar, int meuJogadorId);

    /** Exibe a pergunta e habilita as alternativas. */
    void mostrarPergunta(PerguntaDTO pergunta);

    /** Tira a pergunta da tela (não é a vez do jogador) e mostra um recado. */
    void esconderPergunta(String recado);

    /** Impede novas respostas (já respondeu ou o tempo acabou). */
    void bloquearAlternativas();

    /** Contagem regressiva da pergunta. */
    void atualizarContagem(int segundosRestantes, int segundosTotais);

    /** Resultado da última resposta. */
    void mostrarFeedback(String texto, boolean positivo);

    /** Fim da partida. */
    void mostrarFim(boolean venceu, String vencedor, String motivo, PlacarDTO placarFinal);

    /** Texto de situação (rodapé). */
    void definirStatus(String texto);
}
