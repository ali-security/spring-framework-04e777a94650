/*
 * Copyright 2002-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.web.servlet.view.document;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfStamper;
import com.lowagie.text.pdf.PdfWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.context.ApplicationContextException;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.web.testfixture.servlet.MockHttpServletRequest;
import org.springframework.web.testfixture.servlet.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Tests for {@link AbstractPdfStamperView}.
 */
class PdfStamperViewTests {

	private final MockHttpServletRequest request = new MockHttpServletRequest();

	private final MockHttpServletResponse response = new MockHttpServletResponse();


	@ParameterizedTest
	@ValueSource(strings = {
			"/org/springframework/web/servlet/view/document/../document/form.pdf",
			"org/springframework/web/servlet/view/document/../document/form.pdf",
			"\\org\\springframework\\web\\servlet\\view\\document\\..\\document\\form.pdf",
			"/org/springframework/web/servlet/view/document/%2e%2e/document/form.pdf",
			"/org/springframework/web/servlet/view/document/%2E%2E%2Fdocument/form.pdf",
			"/org/springframework/web/servlet/view/document/%252e%252e/document/form.pdf",
			"/org/springframework/web/servlet/view/document/%zz/form.pdf",
			"../form.pdf",
			"/WEB-INF/pdf/form.pdf",
			"/web-inf/pdf/form.pdf",
			"/%57EB-INF/pdf/form.pdf",
			"classpath:META-INF/form.pdf",
			"classpath:org/springframework/web/servlet/view/document/form.pdf",
			"http://attacker.example.org/evil.pdf",
			"/http://attacker.example.org/evil.pdf",
			"  //http://attacker.example.org/evil.pdf",
			"http%3A//attacker.example.org/evil.pdf",
			"url:http://attacker.example.org/evil.pdf",
			"file:/etc/passwd",
			"file:///etc/passwd",
			"file:form.pdf",
			"/file:form.pdf",
			"   ",
			""
	})
	void invalidPdfResourceLocationIsRejected(String url) {
		AbstractPdfStamperView view = createView(url, new StaticApplicationContext());

		assertThatExceptionOfType(ApplicationContextException.class)
				.isThrownBy(view::readPdfResource)
				.withMessageStartingWith("Invalid PDF resource location");
	}

	@Test
	void absoluteFileUrlToExistingPdfIsRejected(@TempDir Path tempDir) throws Exception {
		// A PDF that exists outside the application and would otherwise be loaded and rendered
		Path pdf = Files.write(tempDir.resolve("secret.pdf"), createPdf());
		AbstractPdfStamperView view = createView(pdf.toUri().toString(), new StaticApplicationContext());

		assertThatExceptionOfType(ApplicationContextException.class)
				.isThrownBy(() -> view.render(Collections.emptyMap(), this.request, this.response))
				.withMessageStartingWith("Invalid PDF resource location");
		assertThat(this.response.getContentAsByteArray()).isEmpty();
	}

	@Test
	void pdfResourceLocationIsNormalized() throws Exception {
		byte[] pdf = createPdf();
		List<String> requestedLocations = new ArrayList<>();
		StaticApplicationContext context = new StaticApplicationContext();
		context.setResourceLoader(new DefaultResourceLoader() {
			@Override
			public Resource getResource(String location) {
				requestedLocations.add(location);
				return new ByteArrayResource(pdf);
			}
		});
		AbstractPdfStamperView view = createView(" //templates\\form.pdf", context);

		view.render(Collections.emptyMap(), this.request, this.response);

		assertThat(requestedLocations).containsExactly("/templates/form.pdf");
		assertThat(this.response.getContentType()).startsWith("application/pdf");
		assertThat(new PdfReader(this.response.getContentAsByteArray()).getNumberOfPages()).isEqualTo(1);
	}


	private static AbstractPdfStamperView createView(String url, StaticApplicationContext context) {
		AbstractPdfStamperView view = new AbstractPdfStamperView() {
			@Override
			protected void mergePdfDocument(Map<String, Object> model, PdfStamper stamper,
					HttpServletRequest request, HttpServletResponse response) {
			}
		};
		view.setUrl(url);
		view.setApplicationContext(context);
		return view;
	}

	private static byte[] createPdf() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Document document = new Document();
		PdfWriter.getInstance(document, out);
		document.open();
		document.add(new Paragraph("Confidential"));
		document.close();
		return out.toByteArray();
	}

}
