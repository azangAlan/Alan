package com.qcby.agent.dto;

import lombok.Data;

@Data
public class Attachment {
    /** "image" or "document" */
    private String type;
    /** image: base64 data URL; document: extracted text */
    private String content;
    /** original filename */
    private String filename;
}
