package com.openbravo.pos.ticket;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import javax.swing.JComboBox;

import org.junit.jupiter.api.Test;

import com.openbravo.data.loader.DataWriteUtils;
import com.openbravo.data.loader.QBFBuilder;
import com.openbravo.data.loader.QBFCompareEnum;
import com.openbravo.data.loader.SerializerWriteBasic;
import com.openbravo.data.loader.Datas;
import com.openbravo.data.loader.SearchTerms;
import com.openbravo.data.gui.ComboBoxValModel;

import static org.assertj.core.api.Assertions.assertThat;

class ProductFilterTest {

	@Test
	void categoryFilterIncludesAllNestedDescendants() {
		CategoryInfo root = category("pijames", null);
		CategoryInfo child = category("hivern", "pijames");
		CategoryInfo grandchild = category("classics", "hivern");
		CategoryInfo sibling = category("samarretes", null);

		String selected = ProductFilter.categoryIdsIncludingDescendants(Arrays.asList(root, child, grandchild, sibling),
				"pijames");

		assertThat(new HashSet<String>(Arrays.asList(selected.split(","))))
				.isEqualTo(new HashSet<String>(Arrays.asList("pijames", "hivern", "classics")));
	}

	@Test
	void categoryFilterKeepsLeafCategoriesNarrow() {
		String selected = ProductFilter.categoryIdsIncludingDescendants(
				Arrays.asList(category("pijames", null), category("hivern", "pijames")), "hivern");

		assertThat(selected).isEqualTo("hivern");
	}

	@Test
	void categoryIdsAreRenderedAsSqlValues() {
		assertThat(QBFCompareEnum.COMP_IN.getExpression("P.CATEGORY", DataWriteUtils.getSQLValue("pijames,hivern")))
				.isEqualTo("P.CATEGORY IN ('pijames', 'hivern')");
	}

	@Test
	void productListCategoryFilterUsesProductCategoryId() throws Exception {
		QBFBuilder builder = new QBFBuilder("SELECT * FROM PRODUCTS P WHERE ?(QBF_FILTER)",
				new String[]{"P.NAME", "P.CATEGORY", "P.BRAND", "P.FAMILY"});
		Object[] filter = new Object[]{QBFCompareEnum.COMP_NONE, null, QBFCompareEnum.COMP_IN, "pijames,hivern",
				QBFCompareEnum.COMP_NONE, null, QBFCompareEnum.COMP_NONE, null};

		QBFBuilder.Query query = builder.build(new SerializerWriteBasic(new Datas[]{Datas.OBJECT, Datas.STRING,
				Datas.OBJECT, Datas.STRING, Datas.OBJECT, Datas.STRING, Datas.OBJECT, Datas.STRING}), filter);

		assertThat(query.sql()).contains("P.CATEGORY IN (?, ?)");
		assertThat(query.parameters()).containsExactly("pijames", "hivern");
	}

	@Test
	void containsFilterRequiresEverySearchTerm() {
		String sql = QBFCompareEnum.COMP_CONTAINS.getExpression("P.NAME", DataWriteUtils.getSQLValue("suje blan"));

		assertThat(sql).isEqualTo("UPPER(P.NAME) LIKE UPPER('%suje%') AND UPPER(P.NAME) LIKE UPPER('%blan%')");
	}

	@Test
	void productTextSearchAllowsEachTermInAnyProductField() throws Exception {
		String fields = SearchTerms.fields("P.NAME", "P.REFERENCE", "P.BRAND", "P.FAMILY", "P.CODE", "CAT.NAME");
		Object[] filter = {QBFCompareEnum.COMP_CONTAINS_ANY, "Farm Dairy", QBFCompareEnum.COMP_NONE, null,
				QBFCompareEnum.COMP_NONE, null, QBFCompareEnum.COMP_NONE, null};
		QBFBuilder builder = new QBFBuilder(
				"SELECT * FROM PRODUCTS P LEFT JOIN CATEGORIES CAT ON P.CATEGORY=CAT.ID " + "WHERE ?(QBF_FILTER)",
				new String[]{fields, "P.CATEGORY", "P.BRAND", "P.FAMILY"});

		QBFBuilder.Query query = builder.build(new SerializerWriteBasic(new Datas[]{Datas.OBJECT, Datas.STRING,
				Datas.OBJECT, Datas.STRING, Datas.OBJECT, Datas.STRING, Datas.OBJECT, Datas.STRING}), filter);

		assertThat(query.sql()).contains("(UPPER(P.NAME) LIKE UPPER(?) ESCAPE '!' OR UPPER(P.REFERENCE) LIKE UPPER(?)")
				.contains("UPPER(CAT.NAME) LIKE UPPER(?) ESCAPE '!') AND ");
		assertThat(query.parameters()).containsExactly("%Farm%", "%Farm%", "%Farm%", "%Farm%", "%Farm%", "%Farm%",
				"%Dairy%", "%Dairy%", "%Dairy%", "%Dairy%", "%Dairy%", "%Dairy%");
	}

	@Test
	void salesProductFinderUsesDescendantsForSelectedCategory() throws Exception {
		ProductFilterSales filter = new ProductFilterSales();
		List<CategoryInfo> categories = Arrays.asList(category("pijames", null), category("hivern", "pijames"));
		filter.setCategories(categories);
		JComboBox<?> category = (JComboBox<?>) field(filter, "m_jCategory").get(filter);
		category.setSelectedIndex(1);

		Object[] value = (Object[]) filter.createValue();

		assertThat(new HashSet<String>(Arrays.asList(value[3].toString().split(","))))
				.isEqualTo(new HashSet<String>(Arrays.asList("pijames", "hivern")));
	}

	@Test
	void salesProductFinderUsesOneTextQueryAndRetainsCategoryFilter() throws Exception {
		ProductFilterSales filter = new ProductFilterSales();
		filter.setCategories(Arrays.asList(category("pijames", null)));
		javax.swing.JTextField search = (javax.swing.JTextField) field(filter, "m_jtxtSearch").get(filter);
		search.setText("Farm Cotton");
		JComboBox<?> category = (JComboBox<?>) field(filter, "m_jCategory").get(filter);
		category.setSelectedIndex(1);

		Object[] value = (Object[]) filter.createValue();

		assertThat(value[6]).isSameAs(QBFCompareEnum.COMP_CONTAINS_ANY);
		assertThat(value[7]).isEqualTo("Farm Cotton");
		assertThat(value[2]).isSameAs(QBFCompareEnum.COMP_IN);
		assertThat(value[3]).isEqualTo("pijames");
	}

	@Test
	void productAdministrationCombinesTextSearchWithCategorySelection() throws Exception {
		ProductFilter filter = new ProductFilter();
		CategoryInfo category = category("pijames", null);
		ComboBoxValModel categories = new ComboBoxValModel(Arrays.asList(null, category));
		categories.setSelectedItem(category);
		field(filter, "m_CategoryModel").set(filter, categories);
		field(filter, "categories").set(filter, Arrays.asList(category));
		((JComboBox<?>) field(filter, "m_jCategory").get(filter)).setModel(categories);
		((javax.swing.JTextField) field(filter, "m_jSearch").get(filter)).setText("Farm Cotton");

		Object[] value = (Object[]) filter.createValue();

		assertThat(value[14]).isSameAs(QBFCompareEnum.COMP_CONTAINS_ANY);
		assertThat(value[15]).isEqualTo("Farm Cotton");
		assertThat(value[6]).isSameAs(QBFCompareEnum.COMP_IN);
		assertThat(value[7]).isEqualTo("pijames");
	}

	private static Field field(Object target, String name) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static CategoryInfo category(String id, String parent) {
		return new CategoryInfo(id, id, parent, (BufferedImage) null);
	}
}
