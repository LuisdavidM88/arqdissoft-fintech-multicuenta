package ec.udla.fintech.cuentas.integracion.bancob;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Lee XML de un sistema externo con las protecciones contra XXE activadas: no se permiten DOCTYPE ni
 * entidades externas.
 */
final class LectorXmlSeguro {

    private LectorXmlSeguro() {
    }

    static Element leerRaiz(String xml) throws ParserConfigurationException, SAXException, IOException {
        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        fabrica.setXIncludeAware(false);
        fabrica.setExpandEntityReferences(false);
        fabrica.setNamespaceAware(false);
        DocumentBuilder lector = fabrica.newDocumentBuilder();
        lector.setErrorHandler(new ErrorHandler() {
            @Override
            public void warning(SAXParseException e) {
                // sin advertencias en consola
            }

            @Override
            public void error(SAXParseException e) throws SAXException {
                throw e;
            }

            @Override
            public void fatalError(SAXParseException e) throws SAXException {
                throw e;
            }
        });
        Document documento = lector.parse(new InputSource(new StringReader(xml)));
        return documento.getDocumentElement();
    }

    static Element hijo(Element padre, String nombre) {
        NodeList nodos = padre.getElementsByTagName(nombre);
        if (nodos.getLength() == 0) {
            throw new IllegalArgumentException("Falta el elemento <" + nombre + "> dentro de <" + padre.getTagName() + ">");
        }
        return (Element) nodos.item(0);
    }

    static String texto(Element padre, String nombre) {
        return hijo(padre, nombre).getTextContent().trim();
    }

    static List<Element> hijosDirectos(Element padre, String nombre) {
        List<Element> resultado = new ArrayList<>();
        NodeList nodos = padre.getChildNodes();
        for (int i = 0; i < nodos.getLength(); i++) {
            Node nodo = nodos.item(i);
            if (nodo.getNodeType() == Node.ELEMENT_NODE && nombre.equals(nodo.getNodeName())) {
                resultado.add((Element) nodo);
            }
        }
        return resultado;
    }
}
