package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class WorkflowCatalogueTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {"en | Ticket management | View, edit, refund and print tickets",
			"es | Gestión de tickets | Consultar, editar, devolver e imprimir tickets",
			"ca | Gestió de tickets | Consultar, editar, retornar i imprimir tickets"})
	public void ticketManagementLabelsMatchAcrossNavigation(String language, String label, String hint) {
		ResourceBundle messages = ResourceBundle.getBundle("pos_messages", Locale.forLanguageTag(language),
				ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
		assertThat(messages.getString("Menu.TicketEdit")).isEqualTo(label);
		assertThat(messages.getString("Workflow.EditSales")).isEqualTo(label);
		assertThat(messages.getString("Workflow.EditSales.Hint")).isEqualTo(hint);
		assertThat(JPanelWelcome.workflowTaskNames()).contains("com.openbravo.pos.sales.JPanelTicketEdits");
	}

	@Test
	public void containsEveryLiveWorkflowDestination() throws Exception {
		assertThat(JPanelWelcome.workflowTaskNames()).hasSize(30)
				.contains("com.openbravo.pos.forms.MenuSalesManagement", "com.openbravo.pos.forms.MenuStockManagement",
						"com.openbravo.pos.reports.JPanelTaxSummary", "com.openbravo.pos.reports.JPanelProductSales",
						"com.openbravo.pos.inventory.BrandsPanel", "com.openbravo.pos.inventory.StockReceivingPanel")
				.doesNotContain("com.openbravo.pos.reports.JPanelSalesSummary");
		for (String taskName : JPanelWelcome.workflowTaskNames()) {
			if (!taskName.startsWith("Menu.") && !"com.openbravo.pos.forms.MenuSalesManagement".equals(taskName)
					&& !"com.openbravo.pos.forms.MenuStockManagement".equals(taskName)) {
				assertThat(Class.forName(taskName)).as(taskName).isNotNull();
			}
		}
	}

	@Test
	public void homeMenuActionUsesAFullSizedHouseIcon() {
		HomeMenuIcon icon = new HomeMenuIcon();
		assertThat(icon.getIconWidth()).isEqualTo(24);
		assertThat(icon.getIconHeight()).isEqualTo(24);
		BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			icon.paintIcon(null, graphics, 0, 0);
		} finally {
			graphics.dispose();
		}
		assertThat(image.getRGB(12, 3) >>> 24).isGreaterThan(0);
		assertThat(image.getRGB(5, 15) >>> 24).isGreaterThan(0);
		MenuPanelAction action = new MenuPanelAction(null, icon, "Menu.Home", "com.openbravo.pos.forms.JPanelWelcome",
				JPanelWelcome.class);
		assertThat(action.getValue(Action.SMALL_ICON)).isSameAs(icon);
	}
}
