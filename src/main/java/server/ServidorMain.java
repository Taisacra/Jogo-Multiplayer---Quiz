package server;

import util.ConexaoH2;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class ServidorMain {

    public static final int PORTA_REGISTRY = 1099; // Porta do RMI Registry

    public static final String NOME_SERVICO = "QuizRemote";

    /**
     * Manter os objetos vivos para o coletor de lixo não descarta e o servidor não parar
     * */
    private static Registry registry;
    private static QuizRemoteImpl quiz;

    public static void main(String[] args) {
        try {

            if (args.length > 0) {
                //Define o IP que será embutido no stub entregue aos clientes. Só é usado se passar o IP como argumento (cenário de duas máquinas).
                System.setProperty("java.rmi.server.hostname", args[0]);
            }

            System.setProperty("sun.rmi.transport.tcp.responseTimeout", "5000"); // Limita a  s a espera por reposta de um cliente numa chamada de callback
            ConexaoH2.inicializarBanco(); // Cria a popula o banco.

            quiz = new QuizRemoteImpl(); // criação do objeto remoto (porta 1100)

            registry = LocateRegistry.createRegistry(PORTA_REGISTRY);// Cria o registry com o nome "QuizRemote" e os clientes já conseguem encontrar a apatir desse norme
            registry.rebind(NOME_SERVICO, quiz);

            System.out.println("Servidor do QUIZ no ar.");
            System.out.println("  RMI Registry: porta " + PORTA_REGISTRY + " (nome \"" + NOME_SERVICO + "\")");
            System.out.println("  Objeto remoto: porta " + QuizRemoteImpl.PORTA_OBJETO);
            System.out.println("  IP anunciado aos clientes: "
                    + System.getProperty("java.rmi.server.hostname", "(não definido: serve só para testes na mesma máquina)"));

        } catch (Exception e) {
            System.err.println("Falha ao iniciar o servidor. Se a porta " + PORTA_REGISTRY
                    + " ou " + QuizRemoteImpl.PORTA_OBJETO + " já está em uso, há outro servidor aberto.");
            e.printStackTrace();
            System.exit(1);
        }
    }
}