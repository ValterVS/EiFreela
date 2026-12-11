package br.dev.valtersilva.eifreela.commercial;

interface TelegramTransport {
    boolean configured();
    String chat();
    Outcome send(String destination, String text);

    enum Outcome { SENT, RETRY, FAILED, UNCERTAIN, UNAUTHORIZED }
}
