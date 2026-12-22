package db.migration;

import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.xml.sax.InputSource;

/**
 * Adds customer-list access to the default employee role without replacing
 * custom permissions.
 */
public class V65__employee_customer_list_permission extends BaseJavaMigration {

	private static final String ROLE_ID = "2";
	private static final String PERMISSION = "com.openbravo.pos.customers.CustomersPanel";

	@Override
	public void migrate(Context context) throws Exception {
		Connection connection = context.getConnection();
		byte[] rawPermissions;
		try (PreparedStatement select = connection.prepareStatement("SELECT PERMISSIONS FROM ROLES WHERE ID = ?")) {
			select.setString(1, ROLE_ID);
			try (ResultSet result = select.executeQuery()) {
				if (!result.next()) {
					return;
				}
				rawPermissions = result.getBytes(1);
			}
		}

		if (rawPermissions == null) {
			return;
		}
		var factory = DocumentBuilderFactory.newInstance();
		factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
		factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
		factory.setXIncludeAware(false);
		factory.setExpandEntityReferences(false);
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
		var document = factory.newDocumentBuilder()
				.parse(new InputSource(new StringReader(new String(rawPermissions, StandardCharsets.UTF_8))));
		var root = document.getDocumentElement();
		if (!"permissions".equals(root.getTagName())) {
			throw new IllegalStateException("Employee role permissions root is not permissions");
		}
		var classes = root.getElementsByTagName("class");
		for (int i = 0; i < classes.getLength(); i++) {
			var name = classes.item(i).getAttributes().getNamedItem("name");
			if (name != null && PERMISSION.equals(name.getNodeValue())) {
				return;
			}
		}

		var permission = document.createElement("class");
		permission.setAttribute("name", PERMISSION);
		root.appendChild(permission);
		var transformerFactory = TransformerFactory.newInstance();
		transformerFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
		var transformer = transformerFactory.newTransformer();
		transformer.setOutputProperty(OutputKeys.ENCODING, StandardCharsets.UTF_8.name());
		var output = new StringWriter();
		transformer.transform(new DOMSource(document), new StreamResult(output));
		String updated = output.toString();
		try (PreparedStatement update = connection.prepareStatement("UPDATE ROLES SET PERMISSIONS = ? WHERE ID = ?")) {
			update.setBytes(1, updated.getBytes(StandardCharsets.UTF_8));
			update.setString(2, ROLE_ID);
			update.executeUpdate();
		}
	}
}
