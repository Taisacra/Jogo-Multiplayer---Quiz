package client;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Ponto de partida do cliente (com tela).
 *
 * Uso:  java -cp ... client.ClienteMain [NOME] [IP_DO_SERVIDOR] [IP_DESTA_MAQUINA] [PORTA_DO_CALLBACK]
 * Todos os argumentos são opcionais: só preenchem os campos da tela de entrada.
 *
 * Dois clientes no MESMO computador precisam de portas de callback diferentes (1101 e 1102, por exemplo).
 */
public class ClienteMain {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception e) {
                // segue com o visual padrão
            }
            JanelaQuiz janela = new JanelaQuiz();
            janela.preencher(
                    args.length > 0 ? args[0] : null,
                    args.length > 1 ? args[1] : null,
                    args.length > 2 ? args[2] : null,
                    args.length > 3 ? args[3] : null);
            janela.setVisible(true);
        });
    }
}
