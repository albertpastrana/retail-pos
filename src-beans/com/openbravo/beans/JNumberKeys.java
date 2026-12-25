//    Openbravo POS is a point of sales application designed for touch screens.
//    Copyright (C) 2007-2009 Openbravo, S.L.
//    http://www.openbravo.com/product/pos
//
//    This file is part of Openbravo POS.
//
//    Openbravo POS is free software: you can redistribute it and/or modify
//    it under the terms of the GNU General Public License as published by
//    the Free Software Foundation, either version 3 of the License, or
//    (at your option) any later version.
//
//    Openbravo POS is distributed in the hope that it will be useful,
//    but WITHOUT ANY WARRANTY; without even the implied warranty of
//    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//    GNU General Public License for more details.
//
//    You should have received a copy of the GNU General Public License
//    along with Openbravo POS.  If not, see <http://www.gnu.org/licenses/>.

package com.openbravo.beans;

import java.awt.ComponentOrientation;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.*;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;

public class JNumberKeys extends javax.swing.JPanel {

	public static final char KEY_DISCOUNT_TOTAL = '\u00a4';
	public static final char KEY_DISCOUNT_LINE = '\u00a5';

	private Vector m_Listeners = new Vector();

	private boolean minusenabled = true;
	private boolean equalsenabled = true;

	/** Creates new form JNumberKeys */
	public JNumberKeys() {
		initComponents();
		applyRetailPOSStyle();

		m_jKey0.addActionListener(new MyKeyNumberListener('0'));
		m_jKey1.addActionListener(new MyKeyNumberListener('1'));
		m_jKey2.addActionListener(new MyKeyNumberListener('2'));
		m_jKey3.addActionListener(new MyKeyNumberListener('3'));
		m_jKey4.addActionListener(new MyKeyNumberListener('4'));
		m_jKey5.addActionListener(new MyKeyNumberListener('5'));
		m_jKey6.addActionListener(new MyKeyNumberListener('6'));
		m_jKey7.addActionListener(new MyKeyNumberListener('7'));
		m_jKey8.addActionListener(new MyKeyNumberListener('8'));
		m_jKey9.addActionListener(new MyKeyNumberListener('9'));
		m_jKeyDot.addActionListener(new MyKeyNumberListener('.'));
		m_jMultiply.addActionListener(new MyKeyNumberListener('*'));
		m_jCE.addActionListener(new MyKeyNumberListener('\u007f'));
		m_jPlus.addActionListener(new MyKeyNumberListener('+'));
		m_jMinus.addActionListener(new MyKeyNumberListener('-'));
		m_jEquals.addActionListener(new MyKeyNumberListener('='));

		javax.swing.JButton[] keys = {m_jKey0, m_jKey1, m_jKey2, m_jKey3, m_jKey4, m_jKey5, m_jKey6, m_jKey7, m_jKey8,
				m_jKey9, m_jKeyDot, m_jMultiply, m_jCE, m_jPlus, m_jMinus, m_jEquals};
		for (javax.swing.JButton key : keys) {
			key.setFocusable(false);
			key.setRequestFocusEnabled(false);
		}
	}

	/**
	 * Change the displayed decimal key without changing the existing key events.
	 */
	public void setDecimalSeparator(char separator) {
		m_jKeyDot.setText(Character.toString(separator));
	}

	/**
	 * Opt-in four-row layout for in-screen account payments. Other screens retain
	 * the existing keypad. Geometry is intentionally fixed to avoid stretching
	 * keys.
	 */
	public void setCompactNumbersOnly() {
		setNumbersOnly(true);
		removeAll();
		int gap = 6;
		int padding = 8;
		setLayout(new java.awt.GridLayout(4, 3, gap, gap));
		setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
		for (javax.swing.JButton key : new javax.swing.JButton[]{m_jKey7, m_jKey8, m_jKey9, m_jKey4, m_jKey5, m_jKey6,
				m_jKey1, m_jKey2, m_jKey3, m_jCE, m_jKey0, m_jKeyDot})
			add(key);
		java.awt.Dimension size = new java.awt.Dimension(230, 226);
		setMinimumSize(size);
		setPreferredSize(size);
		setMaximumSize(size);
		revalidate();
	}

	/**
	 * Applies the NumericKey tokens without coupling this shared bean to src-pos.
	 */
	private void applyRetailPOSStyle() {
		setBackground(tokenColor("retailpos.surface200", 0xece5d6));
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		updateSize();

		Font numberFont = new Font("IBM Plex Mono", Font.BOLD, 24);
		Font actionFont = new Font("IBM Plex Mono", Font.BOLD, 24);
		Font clearFont = UIManager.getFont("defaultFont");
		if (clearFont == null) {
			clearFont = new Font(Font.SANS_SERIF, Font.BOLD, 16);
		} else {
			clearFont = clearFont.deriveFont(Font.BOLD, 16f);
		}
		Color keyBackground = tokenColor("retailpos.surface100", 0xfffdf9);
		Color ink = tokenColor("retailpos.ink", 0x241c14);
		Color mutedInk = tokenColor("retailpos.inkMuted", 0x6b6154);

		styleKey(m_jKey0, "0", numberFont, keyBackground, ink);
		styleKey(m_jKey1, "1", numberFont, keyBackground, ink);
		styleKey(m_jKey2, "2", numberFont, keyBackground, ink);
		styleKey(m_jKey3, "3", numberFont, keyBackground, ink);
		styleKey(m_jKey4, "4", numberFont, keyBackground, ink);
		styleKey(m_jKey5, "5", numberFont, keyBackground, ink);
		styleKey(m_jKey6, "6", numberFont, keyBackground, ink);
		styleKey(m_jKey7, "7", numberFont, keyBackground, ink);
		styleKey(m_jKey8, "8", numberFont, keyBackground, ink);
		styleKey(m_jKey9, "9", numberFont, keyBackground, ink);
		styleKey(m_jKeyDot, ".", numberFont, keyBackground, ink);
		styleKey(m_jCE, "C", clearFont, keyBackground, mutedInk);
		styleKey(m_jMultiply, "*", actionFont, keyBackground, ink);
		styleKey(m_jMinus, "-", actionFont, keyBackground, ink);
		styleKey(m_jPlus, "+", actionFont, keyBackground, ink);
		styleKey(m_jEquals, "=", actionFont, keyBackground, ink);
	}

	private void styleKey(javax.swing.JButton button, String text, Font font, Color background, Color foreground) {
		button.setIcon(null);
		button.setText(text);
		button.setFont(font);
		button.setBackground(background);
		button.setOpaque(false);
		button.setContentAreaFilled(false);
		button.setBorder(BorderFactory.createEmptyBorder());
		button.setUI(new NumericKeyButtonUI());
		button.setForeground(foreground);
		button.putClientProperty("JButton.buttonType", "roundRect");
		button.setMinimumSize(new java.awt.Dimension(56, 56));
		button.setPreferredSize(new java.awt.Dimension(56, 56));
		button.getModel().addChangeListener(event -> button
				.setForeground(button.getModel().isPressed() ? tokenColor("retailpos.onBrand", 0xffffff) : foreground));
	}

	private static Color tokenColor(String key, int fallback) {
		Color color = UIManager.getColor(key);
		return color != null ? color : new Color(fallback);
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(getBackground());
		g.fillRoundRect(0, 0, getWidth(), getHeight(), 32, 32);
		g.dispose();
	}

	private static final class NumericKeyButtonUI extends BasicButtonUI {
		@Override
		public void paint(Graphics graphics, javax.swing.JComponent component) {
			javax.swing.JButton button = (javax.swing.JButton) component;
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			ButtonModel model = button.getModel();
			Color background = model.isPressed()
					? tokenColor("retailpos.brand", 0xb8481f)
					: tokenColor("retailpos.surface100", 0xfffdf9);
			g.setColor(background);
			g.fillRoundRect(0, 0, component.getWidth() - 1, component.getHeight() - 1, 20, 20);
			g.dispose();
			super.paint(graphics, component);
		}
	}

	public void setNumbersOnly(boolean value) {
		m_jEquals.setVisible(!value);
		m_jMinus.setVisible(!value);
		m_jPlus.setVisible(!value);
		m_jMultiply.setVisible(!value);
		updateSize();
	}

	private void updateSize() {
		int columns = m_jEquals != null && m_jEquals.isVisible() ? 4 : 3;
		int width = columns * 56 + (columns - 1) * 5 + 41;
		int height = 5 * 56 + 4 * 5 + 32;
		java.awt.Dimension size = new java.awt.Dimension(width, height);
		setMinimumSize(size);
		setPreferredSize(size);
		setMaximumSize(size);
	}

	public void setDotVisible(boolean value) {
		m_jKeyDot.setVisible(value);
		updateSize();
	}

	@Override
	public void setEnabled(boolean b) {
		super.setEnabled(b);

		m_jKey0.setEnabled(b);
		m_jKey1.setEnabled(b);
		m_jKey2.setEnabled(b);
		m_jKey3.setEnabled(b);
		m_jKey4.setEnabled(b);
		m_jKey5.setEnabled(b);
		m_jKey6.setEnabled(b);
		m_jKey7.setEnabled(b);
		m_jKey8.setEnabled(b);
		m_jKey9.setEnabled(b);
		m_jKeyDot.setEnabled(b);
		m_jMultiply.setEnabled(b);
		m_jCE.setEnabled(b);
		m_jPlus.setEnabled(b);
		m_jMinus.setEnabled(minusenabled && b);
		m_jEquals.setEnabled(equalsenabled && b);
	}

	@Override
	public void setComponentOrientation(ComponentOrientation o) {
		// Nothing to change
	}

	public void setMinusEnabled(boolean b) {
		minusenabled = b;
		m_jMinus.setEnabled(minusenabled && isEnabled());
	}

	public boolean isMinusEnabled() {
		return minusenabled;
	}

	public void setEqualsEnabled(boolean b) {
		equalsenabled = b;
		m_jEquals.setEnabled(equalsenabled && isEnabled());
	}

	public boolean isEqualsEnabled() {
		return equalsenabled;
	}

	public boolean isNumbersOnly() {
		return m_jEquals.isVisible();
	}

	public void addJNumberEventListener(JNumberEventListener listener) {
		m_Listeners.add(listener);
	}
	public void removeJNumberEventListener(JNumberEventListener listener) {
		m_Listeners.remove(listener);
	}

	private class MyKeyNumberListener implements java.awt.event.ActionListener {

		private char m_cCad;

		public MyKeyNumberListener(char cCad) {
			m_cCad = cCad;
		}
		public void actionPerformed(java.awt.event.ActionEvent evt) {

			JNumberEvent oEv = new JNumberEvent(JNumberKeys.this, m_cCad);
			JNumberEventListener oListener;

			for (Enumeration e = m_Listeners.elements(); e.hasMoreElements();) {
				oListener = (JNumberEventListener) e.nextElement();
				oListener.keyPerformed(oEv);
			}
		}
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the FormEditor.
	 */
	// <editor-fold defaultstate="collapsed" desc=" Generated Code
	// ">//GEN-BEGIN:initComponents
	private void initComponents() {
		java.awt.GridBagConstraints gridBagConstraints;

		m_jCE = new javax.swing.JButton();
		m_jMultiply = new javax.swing.JButton();
		m_jMinus = new javax.swing.JButton();
		m_jPlus = new javax.swing.JButton();
		m_jKey9 = new javax.swing.JButton();
		m_jKey8 = new javax.swing.JButton();
		m_jKey7 = new javax.swing.JButton();
		m_jKey4 = new javax.swing.JButton();
		m_jKey5 = new javax.swing.JButton();
		m_jKey6 = new javax.swing.JButton();
		m_jKey3 = new javax.swing.JButton();
		m_jKey2 = new javax.swing.JButton();
		m_jKey1 = new javax.swing.JButton();
		m_jKey0 = new javax.swing.JButton();
		m_jKeyDot = new javax.swing.JButton();
		m_jEquals = new javax.swing.JButton();

		setLayout(new java.awt.GridBagLayout());

		setBorder(new javax.swing.border.EmptyBorder(new java.awt.Insets(5, 5, 5, 5)));
		m_jCE.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnce.png")));
		m_jCE.setFocusPainted(false);
		m_jCE.setFocusable(false);
		m_jCE.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jCE.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 0;
		gridBagConstraints.gridwidth = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		add(m_jCE, gridBagConstraints);

		m_jMultiply.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnmult.png")));
		m_jMultiply.setFocusPainted(false);
		m_jMultiply.setFocusable(false);
		m_jMultiply.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jMultiply.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 2;
		gridBagConstraints.gridy = 0;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(0, 5, 0, 0);
		add(m_jMultiply, gridBagConstraints);

		m_jMinus.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnminus.png")));
		m_jMinus.setFocusPainted(false);
		m_jMinus.setFocusable(false);
		m_jMinus.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jMinus.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 3;
		gridBagConstraints.gridy = 0;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(0, 5, 0, 0);
		add(m_jMinus, gridBagConstraints);

		m_jPlus.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnplus.png")));
		m_jPlus.setFocusPainted(false);
		m_jPlus.setFocusable(false);
		m_jPlus.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jPlus.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 3;
		gridBagConstraints.gridy = 1;
		gridBagConstraints.gridheight = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jPlus, gridBagConstraints);

		m_jKey9.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn9.png")));
		m_jKey9.setFocusPainted(false);
		m_jKey9.setFocusable(false);
		m_jKey9.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey9.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 2;
		gridBagConstraints.gridy = 1;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey9, gridBagConstraints);

		m_jKey8.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn8.png")));
		m_jKey8.setFocusPainted(false);
		m_jKey8.setFocusable(false);
		m_jKey8.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey8.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 1;
		gridBagConstraints.gridy = 1;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey8, gridBagConstraints);

		m_jKey7.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn7.png")));
		m_jKey7.setFocusPainted(false);
		m_jKey7.setFocusable(false);
		m_jKey7.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey7.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 1;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 0, 0, 0);
		add(m_jKey7, gridBagConstraints);

		m_jKey4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn4.png")));
		m_jKey4.setFocusPainted(false);
		m_jKey4.setFocusable(false);
		m_jKey4.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey4.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 0, 0, 0);
		add(m_jKey4, gridBagConstraints);

		m_jKey5.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn5.png")));
		m_jKey5.setFocusPainted(false);
		m_jKey5.setFocusable(false);
		m_jKey5.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey5.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 1;
		gridBagConstraints.gridy = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey5, gridBagConstraints);

		m_jKey6.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn6.png")));
		m_jKey6.setFocusPainted(false);
		m_jKey6.setFocusable(false);
		m_jKey6.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey6.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 2;
		gridBagConstraints.gridy = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey6, gridBagConstraints);

		m_jKey3.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn3.png")));
		m_jKey3.setFocusPainted(false);
		m_jKey3.setFocusable(false);
		m_jKey3.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey3.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 2;
		gridBagConstraints.gridy = 3;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey3, gridBagConstraints);

		m_jKey2.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn2.png")));
		m_jKey2.setFocusPainted(false);
		m_jKey2.setFocusable(false);
		m_jKey2.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey2.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 1;
		gridBagConstraints.gridy = 3;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKey2, gridBagConstraints);

		m_jKey1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn1.png")));
		m_jKey1.setFocusPainted(false);
		m_jKey1.setFocusable(false);
		m_jKey1.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey1.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 3;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 0, 0, 0);
		add(m_jKey1, gridBagConstraints);

		m_jKey0.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btn0.png")));
		m_jKey0.setFocusPainted(false);
		m_jKey0.setFocusable(false);
		m_jKey0.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKey0.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 4;
		gridBagConstraints.gridwidth = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 0, 0, 0);
		add(m_jKey0, gridBagConstraints);

		m_jKeyDot.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btndot.png")));
		m_jKeyDot.setFocusPainted(false);
		m_jKeyDot.setFocusable(false);
		m_jKeyDot.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jKeyDot.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 2;
		gridBagConstraints.gridy = 4;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jKeyDot, gridBagConstraints);

		m_jEquals.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnequals.png")));
		m_jEquals.setFocusPainted(false);
		m_jEquals.setFocusable(false);
		m_jEquals.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jEquals.setRequestFocusEnabled(false);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 3;
		gridBagConstraints.gridy = 3;
		gridBagConstraints.gridheight = 2;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(5, 5, 0, 0);
		add(m_jEquals, gridBagConstraints);

	}
	// </editor-fold>//GEN-END:initComponents

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JButton m_jCE;
	private javax.swing.JButton m_jEquals;
	private javax.swing.JButton m_jKey0;
	private javax.swing.JButton m_jKey1;
	private javax.swing.JButton m_jKey2;
	private javax.swing.JButton m_jKey3;
	private javax.swing.JButton m_jKey4;
	private javax.swing.JButton m_jKey5;
	private javax.swing.JButton m_jKey6;
	private javax.swing.JButton m_jKey7;
	private javax.swing.JButton m_jKey8;
	private javax.swing.JButton m_jKey9;
	private javax.swing.JButton m_jKeyDot;
	private javax.swing.JButton m_jMinus;
	private javax.swing.JButton m_jMultiply;
	private javax.swing.JButton m_jPlus;
	// End of variables declaration//GEN-END:variables

}
