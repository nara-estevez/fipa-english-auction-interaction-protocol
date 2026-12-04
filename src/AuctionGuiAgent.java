import jade.gui.GuiAgent;
import jade.gui.GuiEvent;
import jade.wrapper.ContainerController;
import jade.wrapper.StaleProxyException;

abstract class AuctionGuiAgent extends GuiAgent {
    private static final int CLOSE_WINDOW = 0;
    private boolean closingWindow;

    protected final void requestWindowClose() {
        postGuiEvent(new GuiEvent(this, CLOSE_WINDOW));
    }

    @Override
    protected void onGuiEvent(GuiEvent event) {
        if (event.getType() == CLOSE_WINDOW) {
            closingWindow = true;
            doDelete();
        }
    }

    @Override
    protected void takeDown() {
        if (closingWindow && Boolean.getBoolean("auction.ownsContainer")) {
            ContainerController container = getContainerController();
            // The container can wait for this agent to finish its teardown.
            new Thread(() -> {
                try {
                    container.kill();
                } catch (StaleProxyException ex) {
                    System.err.println("Error al cerrar el contenedor JADE: " + ex);
                }
            }, "auction-container-shutdown").start();
        }
    }
}
