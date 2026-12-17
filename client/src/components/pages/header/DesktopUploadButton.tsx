import React, {
    useCallback,
    useContext,
    useRef,
    useState,
} from 'react';
import {
    FileUpload,
    FileUploadHandlerEvent,
} from 'primereact/fileupload';
import { dependencyFactory } from '@/app/di';
import { SERVICES } from '@/app/di/service-types';
import { IDocumentService } from '@/core/services/document-service';
import MessageServiceContext from '@/app/providers/messages/message-service.context';
import { RootStoreContext } from '@/app/providers/store-provider';

export const useDesktopUpload = () => {
    const fileUploadRef = useRef<FileUpload>(null);
    const [isUploading, setIsUploading] = useState(false);

    const rootStore = useContext(RootStoreContext);
    const documentUploadEnabled =
        rootStore.featureFlagStore.documentUploadEnabled;

    const { messageService } = useContext(MessageServiceContext);

    const openFilePicker = useCallback(() => {
        if (!documentUploadEnabled || isUploading) return;
        fileUploadRef.current?.getInput()?.click();
    }, [documentUploadEnabled, isUploading]);

    const uploadHandler = useCallback(
        async (event: FileUploadHandlerEvent) => {
            const file = event.files[0];

            if (!documentUploadEnabled || !file) {
                event.options.clear();
                return;
            }

            setIsUploading(true);

            try {
                const documentService =
                    dependencyFactory.get<IDocumentService>(
                        SERVICES.IDocumentService,
                    );

                await documentService.uploadDocument(file, messageService);
            } catch {
                // DocumentService handles user-facing upload failures.
            } finally {
                setIsUploading(false);
                event.options.clear();
            }
        },
        [documentUploadEnabled, messageService],
    );

    return {
        fileUploadRef,
        isUploading,
        openFilePicker,
        uploadHandler,
    };
};

interface DesktopUploadInputProps {
    fileUploadRef: React.RefObject<FileUpload>;
    uploadHandler: (event: FileUploadHandlerEvent) => void;
}

export const DesktopUploadInput: React.FC<
    DesktopUploadInputProps
> = ({ fileUploadRef, uploadHandler }) => (
    <FileUpload
        ref={fileUploadRef}
        mode="basic"
        name="file"
        accept=".pdf,.csv,.txt"
        auto
        customUpload
        multiple={false}
        uploadHandler={uploadHandler}
        style={{ display: 'none' }}
    />
);