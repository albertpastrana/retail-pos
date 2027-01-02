package com.openbravo.pos.printer.escpos;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.openbravo.pos.printer.DevicePrinter;
import java.io.ByteArrayOutputStream;
import java.util.HexFormat;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class BarcodeAlignmentTest {

	@ParameterizedTest
	@CsvSource({"T123, bottom, 02, 54313233", "T123, none, 00, 54313233", "R456, bottom, 02, 52343536",
			"R456, none, 00, 52343536"})
	public void centersCode128AndRestoresLeftAlignment(String code, String position, String hri, String payload)
			throws Exception {
		assertArrayEquals(hex("0d0a1b61011d68181d48" + hri + "1d66011d6b49067b42" + payload + "0d0a1b6100"),
				print(new CodesEpson(), DevicePrinter.BARCODE_CODE128, position, code));
	}

	@ParameterizedTest
	@CsvSource({"bottom, 02", "none, 00"})
	public void centersEan13AndPreservesPayloadAndTextPosition(String position, String hri) throws Exception {
		assertArrayEquals(hex("0d0a1b61011d68181d48" + hri + "1d66011d6b02383433333232313130323031000d0a1b6100"),
				print(new CodesEpson(), DevicePrinter.BARCODE_EAN13, position, "8433221102017"));
	}

	@Test
	public void inheritedEscposProfilesUseTheSameAlignmentAndKeepTheirLineEndings() throws Exception {
		for (Codes codes : new Codes[]{new CodesIthaca(), new CodesSurePOS(), new CodesTMU220()}) {
			String newline = codes instanceof CodesSurePOS ? "0d" : "0d0a";
			assertArrayEquals(hex(newline + "1b61011d68181d48021d66011d6b49067b4254313233" + newline + "1b6100"),
					print(codes, DevicePrinter.BARCODE_CODE128, "bottom", "T123"), codes.getClass().getSimpleName());
			assertArrayEquals(
					hex(newline + "1b61011d68181d48021d66011d6b0238343333323231313032303100" + newline + "1b6100"),
					print(codes, DevicePrinter.BARCODE_EAN13, "bottom", "8433221102017"),
					codes.getClass().getSimpleName());
		}
	}

	@Test
	public void unsupportedTypesDoNotChangeAlignment() throws Exception {
		assertArrayEquals(new byte[0], print(new CodesEpson(), "unsupported", "bottom", "T123"));
	}

	@Test
	public void starRetainsItsOwnAlignmentProtocol() throws Exception {
		assertArrayEquals(hex("1b1d61011b6206020218543132331e1b1d6100"),
				print(new CodesStar(), DevicePrinter.BARCODE_CODE128, "bottom", "T123"));
		assertArrayEquals(hex("1b1d61011b62030202503834333332323131303230311e1b1d6100"),
				print(new CodesStar(), DevicePrinter.BARCODE_EAN13, "bottom", "8433221102017"));
	}

	private static byte[] hex(String value) {
		return HexFormat.of().parseHex(value);
	}

	private static byte[] print(Codes codes, String type, String position, String code) throws Exception {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		CountDownLatch closed = new CountDownLatch(1);
		PrinterWritter writer = new PrinterWritter() {
			@Override
			protected void internalWrite(byte[] data) {
				output.writeBytes(data);
			}

			@Override
			protected void internalFlush() {
			}

			@Override
			protected void internalClose() {
				closed.countDown();
			}
		};
		try {
			codes.printBarcode(writer, type, position, code);
		} finally {
			writer.close();
		}
		assertTrue(closed.await(5, TimeUnit.SECONDS), "Printer writer did not finish");
		return output.toByteArray();
	}
}
